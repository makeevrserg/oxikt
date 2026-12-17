import ext_types.callUniffiOneTraitFromExtTypes
import ext_types.callUniffiOneUdlTraitFromExtTypes
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import uniffi_one.UniffiOneTrait
import uniffi_one.UniffiOneUdlTrait

// Kotlin implementations of traits declared by `uniffi_one`, passed to functions of this module's
// library. The Kotlin package of `uniffi_one` belongs to the `sub-lib` module and its library, and
// this library links its own copy of `uniffi_one`.
class ExtTypesForeignTraitTest {
    object ProcMacroImpl : UniffiOneTrait {
        override fun hello() = "kotlin proc-macro impl says hello"
    }

    object UdlImpl : UniffiOneUdlTrait {
        override fun hello() = "kotlin UDL impl says hello"
    }

    @Test
    fun callsForeignTraitDeclaredInAnotherModule() {
        callUniffiOneTraitFromExtTypes(ProcMacroImpl) shouldBe "kotlin proc-macro impl says hello"
        callUniffiOneTraitFromExtTypes(ProcMacroImpl) shouldBe "kotlin proc-macro impl says hello"
    }

    // This crate only knows the trait from a `typedef`, as one without foreign implementations.
    // Only `uniffi_one`'s bindings add its vtable.
    @Test
    fun callsForeignUdlTraitDeclaredInAnotherModule() {
        callUniffiOneUdlTraitFromExtTypes(UdlImpl) shouldBe "kotlin UDL impl says hello"
        callUniffiOneUdlTraitFromExtTypes(UdlImpl) shouldBe "kotlin UDL impl says hello"
    }
}
