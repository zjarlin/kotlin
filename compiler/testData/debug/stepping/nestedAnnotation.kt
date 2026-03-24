// FILE: test.kt

annotation class Anno {
    annotation class Child
}

@Anno
@Anno.Child
fun foo(): String = "O"

class C() {
    @Anno
    @Anno.Child
    fun foo(): String = "K"
}

fun box(): String =
    foo() +
            C().foo()

// EXPECTATIONS JVM_IR
// test.kt:18 box
// test.kt:9 foo
// test.kt:18 box
// test.kt:19 box
// test.kt:11 <init>
// test.kt:19 box
// test.kt:14 foo
// test.kt:18 box
// test.kt:19 box

// EXPECTATIONS NATIVE
// test.kt:18 box
// test.kt:9 foo
// test.kt:18 box
// test.kt:19 box
// test.kt:11 <init>
// test.kt:19 box
// test.kt:14 foo
// test.kt:19 box
// test.kt:18 box
// test.kt:18 box
// test.kt:19 box

// EXPECTATIONS JS_IR
// test.kt:19 box
// test.kt:9 foo
// test.kt:19 box
// test.kt:11 <init>
// test.kt:19 box
// test.kt:14 foo

// EXPECTATIONS WASM
// test.kt:18 $box (4)
// test.kt:9 $foo (20, 23)
// test.kt:19 $box (12)
// test.kt:11 $C.<init> (9)
// test.kt:19 $box (16)
// test.kt:14 $C.foo (24, 27)
// test.kt:18 $box (4)
// test.kt:19 $box (21)
