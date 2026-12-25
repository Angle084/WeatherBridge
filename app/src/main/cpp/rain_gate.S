// This is Dart AOT code, not an AAPCS64 C++ call site. Do not call libc, allocate,
// touch the managed stack, or change the flags seen by the original predicate.
// The verified 18.0.1.4-R snapshot has two saved {fp,lr} pairs around this query.
.text
.balign 4
.hidden wb_original
.hidden wb_snapshot
.hidden wb_locale_query
.global wb_locale_query
.type wb_locale_query, %function
wb_locale_query:
    hint #34
    adrp x16, wb_snapshot
    ldr x16, [x16, :lo12:wb_snapshot]
    sub x17, x30, x16
    movz x16, #0x5d00
    movk x16, #0x41, lsl #16
    eor x17, x17, x16
    cbnz x17, 9f
    adrp x16, wb_snapshot
    ldr x16, [x16, :lo12:wb_snapshot]
    ldr x17, [x29, #8]
    sub x17, x17, x16
    movz x16, #0x5cd8
    movk x16, #0x41, lsl #16
    eor x17, x17, x16
    cbnz x17, 9f
    ldr x17, [x29]
    cbz x17, 9f
    ldr x17, [x17, #8]
    adrp x16, wb_snapshot
    ldr x16, [x16, :lo12:wb_snapshot]
    sub x17, x17, x16
    // Only the minute forecast tap and the two rain-map argument paths.
    movz x16, #0xa948
    movk x16, #0x63, lsl #16
    eor x16, x17, x16
    cbz x16, 1f
    movz x16, #0x0338
    movk x16, #0x98, lsl #16
    eor x16, x17, x16
    cbz x16, 1f
    movz x16, #0x0344
    movk x16, #0x98, lsl #16
    eor x16, x17, x16
    cbnz x16, 9f
1:
    // The build-edition check has already passed. Return the VM's canonical true.
    add x0, x22, #0x20
    ret
9:
    adrp x16, wb_original
    add x16, x16, :lo12:wb_original
    ldar x16, [x16]
    cbz x16, 8f
    br x16
8:
    // Only possible while the framework publishes the original entry. Fail closed.
    add x0, x22, #0x30
    ret
.size wb_locale_query, .-wb_locale_query
.section .note.GNU-stack,"",%progbits
