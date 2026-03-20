// LANGUAGE: +ValueClasses
// IGNORE_BACKEND_K1: ANY
// RUN_PIPELINE_TILL: FRONTEND
// WITH_STDLIB
// JVM_TARGET: 17

@JvmRecord
<!NON_FINAL_JVM_RECORD, VALUE_CLASS_NOT_FINAL!>abstract<!> <!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class Abstract

<!NON_DATA_CLASS_JVM_RECORD!>@JvmRecord<!>
<!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class A<!INLINE_CLASS_CONSTRUCTOR_WRONG_PARAMETERS_SIZE!>(val x: Int, val y: Int)<!>

<!NON_DATA_CLASS_JVM_RECORD!>@JvmRecord<!>
<!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION, WRONG_MODIFIER_TARGET!>value<!> object B

@JvmRecord
data class C(val x: Int, val y: Int)

@JvmRecord
data object <!JVM_RECORD_WITHOUT_PRIMARY_CONSTRUCTOR_PARAMETERS!>D<!>

<!NON_DATA_CLASS_JVM_RECORD!>@JvmRecord<!>
class E(val x: Int, val y: Int)

<!NON_DATA_CLASS_JVM_RECORD!>@JvmRecord<!>
object F

@JvmRecord
<!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class <!JVM_RECORD_EXTENDS_CLASS!>G<!><!INLINE_CLASS_CONSTRUCTOR_WRONG_PARAMETERS_SIZE!>(val x: Int, val y: Int)<!>: <!SUPERTYPE_NOT_INITIALIZED!>Any<!>

<!NON_DATA_CLASS_JVM_RECORD!>@JvmRecord<!>
<!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class H<!INLINE_CLASS_CONSTRUCTOR_WRONG_PARAMETERS_SIZE!>(val x: Int, val y: Int)<!>: Comparable<H> {
    override fun compareTo(other: H): Int = 0
}

@JvmRecord
<!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class <!JVM_RECORD_EXTENDS_CLASS!>I<!><!INLINE_CLASS_CONSTRUCTOR_WRONG_PARAMETERS_SIZE!>(val x: Int, val y: Int)<!>: ArrayList<Int>()

<!VALUE_CLASS_NOT_FINAL!>abstract<!> <!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class J

<!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class ExplicitlyInheritingRecord(val x: Int): <!ILLEGAL_JAVA_LANG_RECORD_SUPERTYPE!><!VALUE_CLASS_CANNOT_EXTEND_CLASSES!>java.lang.Record<!>()<!>

@JvmRecord
<!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class ExplicitlyInheritingRecordWithJvmRecordAnnotation(val x: Int): <!ILLEGAL_JAVA_LANG_RECORD_SUPERTYPE!><!VALUE_CLASS_CANNOT_EXTEND_CLASSES!>java.lang.Record<!>()<!>

/* GENERATED_FIR_TAGS: classDeclaration, data, functionDeclaration, integerLiteral, objectDeclaration, operator,
override, primaryConstructor, propertyDeclaration, value */
