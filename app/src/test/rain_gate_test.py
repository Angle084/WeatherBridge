"""Execute only WeatherBridge's own ARM64 routine on synthetic frames, never a host APK.
Run after both builds: uv run --with unicorn==2.1.4 --with pyelftools==0.32 app/src/test/rain_gate_test.py
"""
from pathlib import Path
import struct
from elftools.elf.elffile import ELFFile
from unicorn import Uc, UC_ARCH_ARM64, UC_MODE_ARM
from unicorn.arm64_const import (
    UC_ARM64_REG_X0, UC_ARM64_REG_X15, UC_ARM64_REG_X22, UC_ARM64_REG_X29,
    UC_ARM64_REG_X30, UC_ARM64_REG_PC, UC_ARM64_REG_SP, UC_ARM64_REG_NZCV,
)

BASE, STACK, ORIG, NULL = 0x30000000, 0x2A0000, 0x1A0000, 0x180000
LANGUAGE, ELIGIBILITY = 0x415D00, 0x415CD8
RAIN = (0x63A948, 0x980338, 0x980344)
OTHER = (0x52FA1C, 0x73A00C, 0x93AE44, 0x943CF4, 0x943D4C,
         0x943DF4, 0x9465F8, 0x961A8C, 0x9C8B10)


def verify(path):
    vm = Uc(UC_ARCH_ARM64, UC_MODE_ARM)
    vm.mem_map(0x100000, 0x200000)
    vm.mem_map(BASE, 0xA10000)
    with path.open('rb') as stream:
        elf = ELFFile(stream)
        assert elf['e_machine'] == 'EM_AARCH64'
        table = elf.get_section_by_name('.symtab')
        names = {s.name: 0x100000 + s['st_value'] for s in table.iter_symbols()}
        for seg in elf.iter_segments():
            if seg['p_type'] == 'PT_LOAD':
                vm.mem_write(0x100000 + seg['p_vaddr'], seg.data())
    put = lambda address, value: vm.mem_write(address, struct.pack('<Q', value))
    put(names['wb_snapshot'], BASE)
    put(names['wb_original'], ORIG)
    tests = 0
    for leaf, parent, caller, allowed in (
        [(LANGUAGE, ELIGIBILITY, pc, True) for pc in RAIN]
        + [(LANGUAGE, ELIGIBILITY, pc, False) for pc in OTHER]
        + [(LANGUAGE + 4, ELIGIBILITY, RAIN[0], False),
           (LANGUAGE, ELIGIBILITY + 4, RAIN[0], False),
           (LANGUAGE, ELIGIBILITY, RAIN[0] + 4, False)]
    ):
        put(STACK, STACK + 16)
        put(STACK + 8, BASE + parent)
        put(STACK + 24, BASE + caller)
        registers = {UC_ARM64_REG_X0: 0x7777, UC_ARM64_REG_X22: NULL,
                     UC_ARM64_REG_X15: STACK, UC_ARM64_REG_X29: STACK,
                     UC_ARM64_REG_X30: BASE + leaf, UC_ARM64_REG_SP: STACK - 1024,
                     UC_ARM64_REG_NZCV: 0x60000000}
        for reg, value in registers.items():
            vm.reg_write(reg, value)
        end = BASE + leaf if allowed else ORIG
        vm.emu_start(names['wb_locale_query'], end, count=60)
        assert vm.reg_read(UC_ARM64_REG_PC) == end, hex(caller)
        if allowed:
            registers[UC_ARM64_REG_X0] = NULL + 0x20
        for reg, value in registers.items():
            assert vm.reg_read(reg) == value, (hex(caller), reg)
        tests += 1
    print(path.parts[-5], tests, 'ARM64 call paths passed')


if __name__ == '__main__':
    out = Path(__file__).resolve().parents[2] / 'build/intermediates/cxx'
    for variant in ['Debug', 'RelWithDebInfo']:
        files = list((out / variant).glob('*/obj/arm64-v8a/libweatherbridge.so'))
        assert files, f'Build {variant} before testing'
        verify(max(files, key=lambda f: f.stat().st_mtime))
