class ClassWithCompanion() {
    companion object {
        @JvmName("myStatCompanionMeth_jvmName_name")
        @JvmExposeBoxed("myStatCompanionMeth_jvmExposeBoxed_name")
        @JvmOverloads
        fun companionFun(
            a: Int,
            @IntroducedAt("1") b: String = "hello",
            @IntroducedAt("2") c: Boolean = true,
        ) = "$this/$b/$c"
    }
}


class ClassWithJvmStaticCompanion() {
    companion object {
        @JvmName("myStatCompanionMeth_jvmName_name")
        @JvmExposeBoxed("myStatCompanionMeth_jvmExposeBoxed_name")
        @JvmStatic
        @JvmOverloads
        fun staticCompanionFun(
            a: Int,
            @IntroducedAt("1") b: String = "hello",
            @IntroducedAt("2") c: Boolean = true,
        ) = "$this/$b/$c"
    }
}