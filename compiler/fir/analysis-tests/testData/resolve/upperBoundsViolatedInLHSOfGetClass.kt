// ISSUE: KT-84585
// RUN_PIPELINE_TILL: BACKEND
// RENDER_DIAGNOSTICS_FULL_TEXT

class Inv<S>
class C<X, Y : X>
typealias TA<T> = C<Inv<String>, Inv<T>>

fun test() {
    <!UPPER_BOUND_VIOLATED_IN_LHS_OF_CLASS_LITERAL_WARNING!>TA<!>::class
}

/* GENERATED_FIR_TAGS: classDeclaration, classReference, functionDeclaration, nullableType, typeAliasDeclaration,
typeAliasDeclarationWithTypeParameter, typeConstraint, typeParameter */
