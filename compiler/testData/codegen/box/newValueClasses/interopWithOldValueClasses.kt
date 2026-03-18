// LANGUAGE: +ValueClasses
// IGNORE_BACKEND_K1: ANY
// CHECK_BYTECODE_LISTING
// WORKS_WHEN_VALUE_CLASS

OPTIONAL_JVM_INLINE_ANNOTATION
value class InnerInline(val x: Int)

value class NewVC(val x: InnerInline, val y: InnerInline)

OPTIONAL_JVM_INLINE_ANNOTATION
value class OuterInline(val x: NewVC)

fun box(): String {
    val inner1 = InnerInline(1)
    val inner2 = InnerInline(2)
    require(inner1.x == 1)
    require(inner2.x == 2)

    val new = NewVC(inner1, inner2)
    require(new.x == inner1)
    require(new.y == inner2)

    val outer = OuterInline(new)
    require(outer.x == new)

    return "OK"
}
