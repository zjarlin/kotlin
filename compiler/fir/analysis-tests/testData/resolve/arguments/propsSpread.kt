// RUN_PIPELINE_TILL: FRONTEND

enum class ButtonStyle {
    Primary,
    Secondary,
}

open class ButtonPropsBase(open val text: String, val inherited: Int)

class AppButtonProps(
    override val text: String,
    val enabled: Boolean = true,
    val loading: Boolean = false,
    val style: ButtonStyle = ButtonStyle.Primary,
    inherited: Int = 0,
) : ButtonPropsBase(text, inherited) {
    val delegatedLabel by <!UNRESOLVED_REFERENCE!>lazy<!> { text.<!UNRESOLVED_REFERENCE!>uppercase<!>() }
    val String.extensionLabel: Int
        get() = length

    fun render(uiLoading: Boolean) {
        AppButton(
            ...AppButtonProps.$props(this).exclude("loading"),
            onClick = {},
            loading = uiLoading,
        )
    }
}

class OtherProps(
    val text: String,
    val count: Int,
)

fun AppButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    loading: Boolean = false,
    style: ButtonStyle = ButtonStyle.Primary,
) {
}

fun smoke(props: AppButtonProps, overrideLoading: Boolean) {
    AppButton(
        ...AppButtonProps.$props(props).exclude("loading"),
        onClick = {},
        loading = overrideLoading,
    )
}

fun inheritedAndDelegatedMembersAreIgnored(props: AppButtonProps) {
    AppButton(...AppButtonProps.$props(props), onClick = {})
}

fun explicitNamedArgumentOverridesExpandedValue(props: AppButtonProps) {
    AppButton(...AppButtonProps.$props(props), onClick = {}, enabled = false)
}

fun laterPropsPackOverridesEarlierOne(first: AppButtonProps, second: AppButtonProps) {
    AppButton(...AppButtonProps.$props(first), ...AppButtonProps.$props(second), onClick = {})
}

fun wrongReceiverType(props: OtherProps) {
    AppButton(<!UNRESOLVED_REFERENCE!>...AppButtonProps.<!UNRESOLVED_REFERENCE!>$props<!>(props)<!>, <!NO_VALUE_FOR_PARAMETER!>onClick = {})<!>
}

fun nullableReceiver(props: AppButtonProps?) {
    AppButton(<!UNRESOLVED_REFERENCE!>...AppButtonProps.<!UNRESOLVED_REFERENCE!>$props<!>(props)<!>, <!NO_VALUE_FOR_PARAMETER!>onClick = {})<!>
}

fun unknownExclude(props: AppButtonProps) {
    <!INAPPLICABLE_CANDIDATE!>AppButton<!>(<!UNRESOLVED_REFERENCE!>...AppButtonProps.<!UNRESOLVED_REFERENCE!>$props<!>(props).exclude("missing")<!>, onClick = {})
}

fun duplicateExclude(props: AppButtonProps) {
    AppButton(<!UNRESOLVED_REFERENCE!>...AppButtonProps.<!UNRESOLVED_REFERENCE!>$props<!>(props).exclude("loading", "loading")<!>, <!NO_VALUE_FOR_PARAMETER!>onClick = {})<!>
}

fun nonLiteralExclude(props: AppButtonProps, name: String) {
    AppButton(<!UNRESOLVED_REFERENCE!>...AppButtonProps.<!UNRESOLVED_REFERENCE!>$props<!>(props).exclude(name)<!>, <!NO_VALUE_FOR_PARAMETER!>onClick = {})<!>
}

fun extraPropertyWithoutMatchingParameter(props: OtherProps) {
    <!INAPPLICABLE_CANDIDATE!>AppButton<!>(<!UNRESOLVED_REFERENCE!>...OtherProps.<!UNRESOLVED_REFERENCE!>$props<!>(props)<!>, onClick = {})
}

fun excludingRequiredParameter(props: AppButtonProps) {
    AppButton(<!UNRESOLVED_REFERENCE!>...AppButtonProps.<!UNRESOLVED_REFERENCE!>$props<!>(props).exclude("text")<!>, <!NO_VALUE_FOR_PARAMETER!>onClick = {})<!>
}

/* GENERATED_FIR_TAGS: classDeclaration, enumDeclaration, enumEntry, functionDeclaration, functionalType, getter,
integerLiteral, lambdaLiteral, nullableType, override, primaryConstructor, propertyDeclaration, propertyDelegate,
propertyWithExtensionReceiver, starProjection, stringLiteral, thisExpression */

/* GENERATED_FIR_TAGS: classDeclaration, enumDeclaration, enumEntry, functionDeclaration, functionalType, getter,
integerLiteral, lambdaLiteral, nullableType, override, primaryConstructor, propertyDeclaration, propertyDelegate,
propertyWithExtensionReceiver, starProjection, stringLiteral, thisExpression */
