// ISSUE: KT-82637
// TARGET_BACKEND: NATIVE
// DISABLE_IR_VISIBILITY_CHECKS: NATIVE
// ^^^ Because AtomicFU plugin generates an IR property reference node that refers to a private property, KT-85180.

// FILE: foo.kt
class Foo {
    internal val a: kotlinx.atomicfu.AtomicInt = kotlinx.atomicfu.atomic(0)

    inline internal fun bar() {
        a.compareAndSet(0, 1)
    }
}

// FILE: bar.kt
fun box(): String {
    val foo = Foo()
    foo.bar()

    val result = foo.a.value
    return if (result == 1) "OK" else "FAIL: $result"
}
