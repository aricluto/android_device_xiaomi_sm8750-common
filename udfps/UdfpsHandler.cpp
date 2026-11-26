/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-FileCopyrightText: Paranoid Android
 * SPDX-License-Identifier: Apache-2.0
 */

#define LOG_TAG "UdfpsHandler.xiaomi_sm8750"

#include <aidl/android/hardware/biometrics/fingerprint/BnFingerprint.h>
#include <android-base/logging.h>
#include <android-base/unique_fd.h>

#include <dirent.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <linux/input.h>
#include <poll.h>
#include <sys/eventfd.h>
#include <sys/ioctl.h>
#include <unistd.h>

#include <atomic>
#include <cerrno>
#include <condition_variable>
#include <cstring>
#include <fstream>
#include <memory>
#include <mutex>
#include <sstream>
#include <string>
#include <thread>

#include "UdfpsHandler.h"

#define COMMAND_FOD_PRESS_STATUS 1
#define COMMAND_FOD_PRESS_X 2
#define COMMAND_FOD_PRESS_Y 3
#define PARAM_FOD_PRESSED 1
#define PARAM_FOD_RELEASED 0
namespace {

// Input device of the touchscreen, which reports every touch, including those
// on the sensor area.
constexpr const char* kInputDir = "/dev/input";
constexpr const char* kTouchscreenName = "Xiaomi_Touch_Input_0";

template <typename T>
static void set(const std::string& path, const T& value) {
    std::ofstream file(path);
    file << value;
}

static void traceResolver(const std::string& message) {
    std::ofstream trace("/data/local/tmp/udfps-resolver.log", std::ios::app);
    trace << message << '\n';
}

std::string findTouchscreen() {
    std::unique_ptr<DIR, decltype(&closedir)> dir(opendir(kInputDir), closedir);
    if (!dir) {
        PLOG(ERROR) << "Failed to open " << kInputDir;
        return {};
    }

    while (struct dirent* entry = readdir(dir.get())) {
        if (strncmp(entry->d_name, "event", strlen("event")) != 0) {
            continue;
        }
        std::string path = std::string(kInputDir) + "/" + entry->d_name;
        android::base::unique_fd fd(open(path.c_str(), O_RDONLY | O_CLOEXEC));
        char name[64] = {};
        if (fd >= 0 && ioctl(fd.get(), EVIOCGNAME(sizeof(name) - 1), name) >= 0 &&
            strcmp(name, kTouchscreenName) == 0) {
            return path;
        }
    }

    LOG(ERROR) << "Touchscreen " << kTouchscreenName << " not found";
    return {};
}

// Whether the device reports BTN_TOUCH at all. Without it the touch state can't
// be told from the key state, so a lift would be inferred on every press.
bool hasBtnTouch(int fd) {
    uint8_t keys[KEY_MAX / 8 + 1] = {};
    if (ioctl(fd, EVIOCGBIT(EV_KEY, sizeof(keys)), keys) < 0) {
        return false;
    }
    return keys[BTN_TOUCH / 8] & (1 << (BTN_TOUCH % 8));
}

// Whether any finger is on the touchscreen. BTN_TOUCH is only released when the
// last one lifts. Without the state, assume a finger is on it and wait for the
// release event: a release with the finger on the sensor would spoil the
// reference image.
bool isTouching(int fd) {
    uint8_t keys[KEY_MAX / 8 + 1] = {};
    if (ioctl(fd, EVIOCGKEY(sizeof(keys)), keys) < 0) {
        PLOG(ERROR) << "Failed to read the touchscreen state";
        return true;
    }
    return keys[BTN_TOUCH / 8] & (1 << (BTN_TOUCH % 8));
}

}  // anonymous namespace

class SM8750UdfpsHandler : public UdfpsHandler {
  public:
    void init(fingerprint_device_t* device) {
        mDevice = device;
        initQfpNativePointerApi();
        LOG(INFO) << __func__;

        mWakeFd.reset(eventfd(0, EFD_CLOEXEC | EFD_NONBLOCK));
        if (mWakeFd < 0) {
            PLOG(ERROR) << "Failed to create the release watcher eventfd";
            return;
        }
        std::thread(&SM8750UdfpsHandler::watchReleases, this).detach();
    }

    void onFingerDown(uint32_t x, uint32_t y, float minor, float major) {
        LOG(DEBUG) << __func__ << " x: " << x << ", y: " << y << ", minor: " << minor
                   << ", major: " << major;
        if (!mDevice) {
            LOG(ERROR) << __func__ << ": fingerprint HAL device is unavailable";
            return;
        }

        {
            std::lock_guard lock(mCommandMutex);
            mFingerDown = true;
            mPressId++;
            pressChanged();
        }

        // QFP's native pointer API consumes the touch axes and derives a contact
        // area from them. The Xiaomi extCmd compatibility path only forwards X/Y
        // and calls QFP with minor=major=0, which makes ultrasonic enrollment
        // captures fail with vendor acquired 28 (QFP enroll result -100).
        refreshQfpServiceWrapper();
        if (mQfpServiceWrapper && mQfpOnPointerDown) {
            mQfpOnPointerDown(mQfpServiceWrapper, 0, x, y, minor, major);
            return;
        }

        if (mDevice->onPointerDown) {
            mDevice->onPointerDown(mDevice, 0, x, y, minor, major);
            return;
        }

        if (!mDevice->extCmd) {
            LOG(ERROR) << __func__ << ": fingerprint HAL pointer APIs are unavailable";
            return;
        }
        mDevice->extCmd(mDevice, COMMAND_FOD_PRESS_X, x);
        mDevice->extCmd(mDevice, COMMAND_FOD_PRESS_Y, y);
        mDevice->extCmd(mDevice, COMMAND_FOD_PRESS_STATUS, PARAM_FOD_PRESSED);
    }

    void onFingerUp() {
        LOG(DEBUG) << __func__;
        if (!mDevice) {
            LOG(ERROR) << __func__ << ": fingerprint HAL device is unavailable";
            return;
        }

        std::lock_guard lock(mCommandMutex);
        release();
    }

        refreshQfpServiceWrapper();
        if (mQfpServiceWrapper && mQfpOnPointerUp) {
            mQfpOnPointerUp(mQfpServiceWrapper, 0);
            return;
        }

        if (mDevice->onPointerUp) {
            mDevice->onPointerUp(mDevice, 0);
            return;
        }

        if (!mDevice->extCmd) {
            LOG(ERROR) << __func__ << ": fingerprint HAL pointer APIs are unavailable";
            return;
        }
        mDevice->extCmd(mDevice, COMMAND_FOD_PRESS_X, 0);
        mDevice->extCmd(mDevice, COMMAND_FOD_PRESS_Y, 0);
        mDevice->extCmd(mDevice, COMMAND_FOD_PRESS_STATUS, PARAM_FOD_RELEASED);
    }

    void onAcquired(int32_t result, int32_t vendorCode) {
        LOG(DEBUG) << __func__ << " result: " << result << " vendorCode: " << vendorCode;
        // QFP sends vendor acquired messages (notably 28, 201 and 202) while its
        // enroll/authenticate operation is still active. Calling extCmd(FINGER_UP)
        // synchronously from this callback re-enters the lower HAL and makes QFP
        // cancel an otherwise successful enrollment capture. Only forward a real
        // pointer-up from the framework, or release the sensor while cancelling.
    }

    void cancel() {
        LOG(INFO) << __func__;
        onFingerUp();
    }

  private:
    using QfpOnPointerDown = int (*)(void*, int32_t, int32_t, int32_t, float, float);
    using QfpOnPointerUp = int (*)(void*, int32_t);

    // The module takes its reference image of the empty sensor when the finger
    // is released, and can't detect the next finger until it has one, so a
    // press must end with a real release. Called with mCommandMutex held.
    void release() {
        if (!mFingerDown) {
            return;
        }
        mFingerDown = false;
        mPressId++;
        pressChanged();

        refreshQfpServiceWrapper();
        if (mQfpServiceWrapper && mQfpOnPointerUp) {
            mQfpOnPointerUp(mQfpServiceWrapper, 0);
            return;
        }

        if (mDevice->onPointerUp) {
            mDevice->onPointerUp(mDevice, 0);
            return;
        }

        if (!mDevice->extCmd) {
            LOG(ERROR) << __func__ << ": fingerprint HAL pointer APIs are unavailable";
            return;
        }
        mDevice->extCmd(mDevice, COMMAND_FOD_PRESS_X, 0);
        mDevice->extCmd(mDevice, COMMAND_FOD_PRESS_Y, 0);
        mDevice->extCmd(mDevice, COMMAND_FOD_PRESS_STATUS, PARAM_FOD_RELEASED);
    }

    // Wakes the release watcher. Called with mCommandMutex held.
    void pressChanged() {
        mPressChanged.notify_all();
        const uint64_t wake = 1;
        if (mWakeFd >= 0 && write(mWakeFd.get(), &wake, sizeof(wake)) < 0) {
            PLOG(ERROR) << "Failed to wake the release watcher";
        }
    }

    // The framework only forwards the release of a finger while it authenticates
    // or enrolls, and drops it when the finger is still down as the operation
    // ends, such as after a successful unlock. Watch the touchscreen during every
    // press, and end the press when the last finger leaves it, if the framework
    // hasn't already.
    void watchReleases() {
        for (;;) {
            uint32_t pressId;
            {
                std::unique_lock lock(mCommandMutex);
                mPressChanged.wait(lock, [this] { return mFingerDown.load(); });
                pressId = mPressId;
            }

            if (mTouchscreenPath.empty()) {
                mTouchscreenPath = findTouchscreen();
            }
            android::base::unique_fd fd(
                    open(mTouchscreenPath.c_str(), O_RDONLY | O_CLOEXEC | O_NONBLOCK));
            if (fd >= 0 && !hasBtnTouch(fd.get())) {
                // Nothing to watch: leave the press to the framework.
                LOG(WARNING) << "Touchscreen does not report BTN_TOUCH; not watching releases";
                fd.reset();
                mTouchscreenPath.clear();
                while (mTouchscreenPath.empty() && mFingerDown) {
                    waitForPressEnd(pressId);
                }
                continue;
            }
            if (fd < 0) {
                PLOG(ERROR) << "Failed to open " << mTouchscreenPath;
                mTouchscreenPath.clear();
                waitForPressEnd(pressId);
                continue;
            }

            if (waitForLift(fd.get(), pressId)) {
                std::lock_guard lock(mCommandMutex);
                if (mFingerDown && mPressId == pressId) {
                    LOG(DEBUG) << "Finger lifted from the touchscreen";
                    release();
                }
            }
        }
    }

    // Returns true when the touchscreen reports no finger, false when the press
    // ends first.
    bool waitForLift(int fd, uint32_t pressId) {
        bool touching = isTouching(fd);
        bool resync = false;
        while (touching) {
            struct pollfd fds[] = {{.fd = fd, .events = POLLIN},
                                   {.fd = mWakeFd.get(), .events = POLLIN}};
            if (poll(fds, 2, -1) < 0) {
                if (errno == EINTR) {
                    continue;
                }
                PLOG(ERROR) << "Failed to poll the touchscreen";
                waitForPressEnd(pressId);
                return false;
            }

            if (fds[1].revents & POLLIN) {
                uint64_t wake;
                if (read(mWakeFd.get(), &wake, sizeof(wake)) < 0) {
                    PLOG(ERROR) << "Failed to read the release watcher eventfd";
                }
            }
            if (!mFingerDown || mPressId != pressId) {
                return false;
            }
            if (fds[0].revents & (POLLERR | POLLHUP)) {
                LOG(ERROR) << "Touchscreen input device gone";
                mTouchscreenPath.clear();
                waitForPressEnd(pressId);
                return false;
            }

            struct input_event events[64];
            ssize_t size;
            while ((size = read(fd, events, sizeof(events))) > 0) {
                for (size_t i = 0; i < size / sizeof(events[0]); i++) {
                    const auto& event = events[i];
                    if (event.type == EV_KEY && event.code == BTN_TOUCH) {
                        touching = event.value != 0;
                    } else if (event.type == EV_SYN && event.code == SYN_DROPPED) {
                        resync = true;
                    } else if (event.type == EV_SYN && event.code == SYN_REPORT && resync) {
                        // Events were lost: read the state instead.
                        resync = false;
                        touching = isTouching(fd);
                    }
                }
            }
        }
        return true;
    }

    void waitForPressEnd(uint32_t pressId) {
        std::unique_lock lock(mCommandMutex);
        mPressChanged.wait(lock, [this, pressId] { return !mFingerDown || mPressId != pressId; });
    }

    void initQfpNativePointerApi() {
        traceResolver("initQfpNativePointerApi: enter");
        if (!mDevice || !mDevice->extCmd) {
            traceResolver("initQfpNativePointerApi: missing device/extCmd");
            return;
        }

        Dl_info extCmdInfo = {};
        if (!dladdr(reinterpret_cast<void*>(mDevice->extCmd), &extCmdInfo) ||
            !extCmdInfo.dli_fbase || !extCmdInfo.dli_fname) {
            LOG(WARNING) << __func__ << ": cannot identify the loaded fingerprint HAL";
            traceResolver("initQfpNativePointerApi: dladdr failed");
            return;
        }

        traceResolver(std::string("initQfpNativePointerApi: HAL=") + extCmdInfo.dli_fname);

        void* handle = dlopen(extCmdInfo.dli_fname, RTLD_NOW | RTLD_NOLOAD);
        if (!handle) {
            LOG(WARNING) << __func__ << ": cannot open " << extCmdInfo.dli_fname;
            traceResolver(std::string("initQfpNativePointerApi: dlopen failed: ") + dlerror());
            return;
        }

        auto onPointerDown = reinterpret_cast<QfpOnPointerDown>(
                dlsym(handle, "_ZN17QfpServiceWrapper13onPointerDownEiiiff"));
        auto onPointerUp = reinterpret_cast<QfpOnPointerUp>(
                dlsym(handle, "_ZN17QfpServiceWrapper11onPointerUpEi"));

        const auto base = reinterpret_cast<uintptr_t>(extCmdInfo.dli_fbase);
        const auto extCmdOffset = reinterpret_cast<uintptr_t>(mDevice->extCmd) - base;
        const auto downOffset = reinterpret_cast<uintptr_t>(onPointerDown) - base;
        const auto upOffset = reinterpret_cast<uintptr_t>(onPointerUp) - base;

        std::ostringstream offsets;
        offsets << "initQfpNativePointerApi: offsets ext=0x" << std::hex << extCmdOffset
                << " down=0x" << downOffset << " up=0x" << upOffset;
        traceResolver(offsets.str());

        // fingerprint.qcom_us.default from haotian OS3.0.302.0 keeps the
        // QfpServiceWrapper shared_ptr in a file-local global. Its legacy HMI
        // deliberately leaves the native pointer callbacks empty and extCmd
        // consequently supplies zero touch axes. Only use the private slot after
        // validating all exported entry points against this exact blob layout.
        constexpr uintptr_t kExtCmdOffset = 0xdd74;
        constexpr uintptr_t kOnPointerDownOffset = 0x123c0;
        constexpr uintptr_t kOnPointerUpOffset = 0x124e8;
        constexpr uintptr_t kQfpServiceWrapperSlotOffset = 0x1c2e0;
        if (extCmdOffset != kExtCmdOffset || downOffset != kOnPointerDownOffset ||
            upOffset != kOnPointerUpOffset) {
            LOG(WARNING) << __func__ << ": unsupported fingerprint HAL layout; using extCmd"
                         << " extCmd=0x" << std::hex << extCmdOffset << " down=0x" << downOffset
                         << " up=0x" << upOffset;
            dlclose(handle);
            traceResolver("initQfpNativePointerApi: layout rejected");
            return;
        }

        mQfpServiceWrapperSlot = reinterpret_cast<void**>(base + kQfpServiceWrapperSlotOffset);
        mQfpOnPointerDown = onPointerDown;
        mQfpOnPointerUp = onPointerUp;
        mQfpHalHandle = handle;
        refreshQfpServiceWrapper();
        if (!mQfpServiceWrapper) {
            // The lower HAL constructs QfpServiceWrapper in set_active_group(),
            // after this handler's init() has already run. Keep the validated
            // entry points and resolve the object lazily on the first touch.
            LOG(INFO) << __func__ << ": QfpServiceWrapper resolution deferred";
            traceResolver("initQfpNativePointerApi: wrapper resolution deferred");
            return;
        }
        LOG(INFO) << __func__ << ": enabled QFP native pointer API";
        traceResolver("initQfpNativePointerApi: enabled");
    }

    void refreshQfpServiceWrapper() {
        if (!mQfpServiceWrapper && mQfpServiceWrapperSlot && *mQfpServiceWrapperSlot) {
            mQfpServiceWrapper = *mQfpServiceWrapperSlot;
            traceResolver("refreshQfpServiceWrapper: enabled");
        }
    }

    fingerprint_device_t* mDevice = nullptr;
    void* mQfpHalHandle = nullptr;
    void** mQfpServiceWrapperSlot = nullptr;
    void* mQfpServiceWrapper = nullptr;
    QfpOnPointerDown mQfpOnPointerDown = nullptr;
    QfpOnPointerUp mQfpOnPointerUp = nullptr;

    // Serializes the commands of a press with those of the release watcher,
    // which sends them from its own thread.
    std::mutex mCommandMutex;
    std::condition_variable mPressChanged;
    std::atomic<bool> mFingerDown = false;
    std::atomic<uint32_t> mPressId = 0;

    // Release watcher, woken through mWakeFd when a press ends.
    android::base::unique_fd mWakeFd;
    std::string mTouchscreenPath;
};

static UdfpsHandler* create() {
    return new SM8750UdfpsHandler();
}

static void destroy(UdfpsHandler* handler) {
    delete handler;
}

extern "C" UdfpsHandlerFactory UDFPS_HANDLER_FACTORY = {
        .create = create,
        .destroy = destroy,
};
