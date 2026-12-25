#include <android/log.h>
#include <atomic>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <dlfcn.h>
#include <link.h>

// LSPosed's native module ABI. The module never opens or rewrites APKs or partitions.
struct NativeApi {
    uint32_t version;
    int (*hook)(void*, void*, void**);
    int (*unhook)(void*);
};
using OnLoad = void (*)(const char*, void*);
extern "C" {
__attribute__((visibility("hidden"))) void* wb_original = nullptr;
__attribute__((visibility("hidden"))) uintptr_t wb_snapshot = 0;
void wb_locale_query();
}

namespace {
constexpr char kTag[] = "WeatherBridge";
constexpr char kProcess[] = "com.miui.weather2";
constexpr uint8_t kBuildId[] = {
    0x4f,0x1b,0xda,0xed,0x7b,0x8f,0xb6,0x8e,0x56,0xbd,0xe6,0x44,0x31,0x23,0xe1,0x6c
};
constexpr uintptr_t kQuery = 0x415d0c;
struct Check { uintptr_t offset; uint32_t word; };
constexpr Check kChecks[] = {
    {0x415ca4, 0xa9bf79fd}, {0x415ca8, 0xaa0f03fd}, {0x415ccc, 0x9413c86d},
    {0x415cd0, 0x36200060}, {0x415cd4, 0x94000006}, {0x415cec, 0xa9bf79fd},
    {0x415cf0, 0xaa0f03fd}, {0x415cfc, 0x94000004}, {kQuery, 0xa9bf79fd},
    {kQuery+4, 0xaa0f03fd}, {kQuery+8, 0xd10041ef}, {kQuery+12, 0xf85ff020},
    {0x415d38, 0xf9670370}, {0x63a944, 0x97f76cd8}, {0x63a948, 0x372008c0},
    {0x63aa5c, 0x940d15d2}, {0x980334, 0x97ea565c}, {0x980338, 0x37203900},
    {0x980340, 0x97ea5659}, {0x980344, 0x372038a0}, {0x980870, 0x91405f70},
    {0x980974, 0x91405f70}, {0x9ca274, 0x97fed7cc}
};
const NativeApi* api = nullptr;
std::atomic_flag attempted = ATOMIC_FLAG_INIT;

bool weatherProcess() {
    char value[64] = {};
    FILE* f = fopen("/proc/self/cmdline", "re");
    if (!f) return false;
    const size_t count = fread(value, 1, sizeof(value)-1, f);
    fclose(f);
    return count >= sizeof(kProcess) && strcmp(value, kProcess) == 0;
}

const char* baseName(const char* name) {
    const char* slash = strrchr(name, '/');
    return slash ? slash+1 : name;
}

bool matches(const dl_phdr_info* image) {
    bool ro = false, rx = false;
    for (ElfW(Half) i = 0; i < image->dlpi_phnum; ++i) {
        const auto& s = image->dlpi_phdr[i];
        if (s.p_type != PT_LOAD) continue;
        if (s.p_flags == PF_R && s.p_vaddr == 0 && s.p_filesz == 0x2d24b2) ro = true;
        if (s.p_flags == (PF_R | PF_X) && s.p_vaddr == 0x2e0000 && s.p_filesz == 0x715900) rx = true;
    }
    if (!ro || !rx || !image->dlpi_addr) return false;
    const auto* base = reinterpret_cast<const uint8_t*>(image->dlpi_addr);
    if (memcmp(base+0x1d8, kBuildId, sizeof(kBuildId)) != 0) return false;
    for (const auto& check : kChecks) {
        uint32_t actual;
        memcpy(&actual, base+check.offset, sizeof(actual));
        if (actual != check.word) return false;
    }
    return true;
}

void loaded(const char* name, void* handle) {
    if (!name || !handle || strcmp(baseName(name), "libapp.so") != 0 || !weatherProcess()) return;
    if (attempted.test_and_set()) return;
    // Handle only a fresh, matching AOT load. Never patch a live isolate or another Flutter app.
    uintptr_t base = 0;
    dl_iterate_phdr([](dl_phdr_info* image, size_t, void* out) {
        if (!image->dlpi_name || strcmp(baseName(image->dlpi_name), "libapp.so") != 0 || !matches(image)) return 0;
        *static_cast<uintptr_t*>(out) = image->dlpi_addr;
        return 1;
    }, &base);
    if (!base || reinterpret_cast<uintptr_t>(dlsym(handle, "_kDartIsolateSnapshotInstructions")) != base+0x2f6940) {
        __android_log_write(ANDROID_LOG_WARN, kTag, "Rain: snapshot mismatch, skipped");
        return;
    }
    wb_snapshot = base;
    const int result = api->hook(reinterpret_cast<void*>(base+kQuery),
        reinterpret_cast<void*>(wb_locale_query), &wb_original);
    const bool ready = result == 0 && wb_original != nullptr;
    if (!ready && result == 0) api->unhook(reinterpret_cast<void*>(base+kQuery));
    __android_log_write(ready ? ANDROID_LOG_INFO : ANDROID_LOG_WARN, kTag,
        ready ? "Rain: weather locale adapter installed" : "Rain: native adapter unavailable");
}
} // namespace

extern "C" __attribute__((visibility("default"))) OnLoad native_init(const NativeApi* entries) {
    if (!entries || !entries->hook || !entries->unhook) return nullptr;
    // ART reloads may retire the module in System SDK. Never retain a native listener there.
    // HYOS may still be naming the weather child; loaded() checks the final name again.
    char cmd[64] = {};
    FILE* current = fopen("/proc/self/cmdline", "re");
    if (!current) return nullptr;
    const size_t read = fread(cmd, 1, sizeof(cmd)-1, current);
    fclose(current);
    if (read == 0 || strcmp(cmd, "com.miui.core") == 0) return nullptr;
    api = entries;
    return loaded;
}
