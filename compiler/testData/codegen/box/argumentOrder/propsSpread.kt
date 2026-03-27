// IGNORE_BACKEND_K1: ANY

open class Base(open val text: String, val inherited: Int)

class Props(
    override val text: String,
    val enabled: Boolean = true,
    val loading: Boolean = false,
    val style: String = "Primary",
    inherited: Int = 0,
) : Base(text, inherited) {
    val delegatedLabel by lazy { text.lowercase() }
    val String.extensionLabel: Int
        get() = length
}

fun render(
    text: String,
    onClick: () -> Unit = {},
    enabled: Boolean = true,
    loading: Boolean = false,
    style: String = "Primary",
): String {
    onClick()
    return "$text|$enabled|$loading|$style"
}

fun renderBase(
    text: String,
    style: String = "base",
): String {
    return "$text|$style"
}

fun box(): String {
    val first = Props("first", enabled = true, loading = false, style = "Primary", inherited = 1)
    val second = Props("second", enabled = false, loading = true, style = "Secondary", inherited = 2)

    val smoke = with(first) {
        render(
            ...Props.$props(this).exclude("loading"),
            onClick = {},
            loading = true,
        )
    }
    if (smoke != "first|true|true|Primary") return "smoke:$smoke"

    val merged = render(
        ...Props.$props(first),
        ...Props.$props(second).exclude("loading"),
        onClick = {},
        loading = false,
    )
    if (merged != "second|false|false|Secondary") return "merged:$merged"

    val defaulted = render(
        ...Props.$props(second).exclude("style"),
        onClick = {},
    )
    if (defaulted != "second|false|true|Primary") return "defaulted:$defaulted"

    val overridden = render(
        ...Props.$props(second),
        onClick = {},
        enabled = true,
    )
    if (overridden != "second|true|true|Secondary") return "overridden:$overridden"

    val viaBase = renderBase(...Base.$props(second).exclude("inherited"))
    if (viaBase != "second|base") return "viaBase:$viaBase"

    return "OK"
}
