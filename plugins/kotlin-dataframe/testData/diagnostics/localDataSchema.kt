import org.jetbrains.kotlinx.dataframe.annotations.*

fun main() {
    @DataSchema
    data <!DATA_SCHEMA_LOCAL_DECLARATION!>class <!DATA_SCHEMA_DECLARATION_VISIBILITY!>Local<!><!>(val a: Int)
}
