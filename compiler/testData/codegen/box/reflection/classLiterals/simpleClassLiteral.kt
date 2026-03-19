// WITH_REFLECT
// The test is moved to another package in android tests

package test

class A

fun box(): String {
    val klass = A::class
    return if (klass.toString() == "class test.A") "OK" else "Fail: $klass"
}
