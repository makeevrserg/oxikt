import io.kotest.matchers.shouldBe
import module_a.ModACallback
import module_a.differentCrateCallCallback
import module_a.greet
import module_a.modACallOwnCallback
import module_a.testGetInt
import module_b.createTestObject
import module_b.createTestRecord
import module_b.modBCallCallback
import rust_common.TestCallback
import rust_common.sameCrateCallCallback
import kotlin.test.Test

class MultiModuleTest {
    @Test
    fun testRecord() {
        val r = createTestRecord(1337, "asdf", listOf(42))
        testGetInt(r) shouldBe 1337
    }

	@Test
	fun testObject() {
		val o = createTestObject("John")
		o.getName() shouldBe "John"
		greet(o) shouldBe "Hello John!"
	}

    // One Kotlin implementation of a `rust_common` trait, passed to the libraries of all three
    // modules. `module_b` is used first, so `rust_common` adds its vtable after `module_b`'s
    // library was added, and the registry must install it into that library afterwards.
    @Test
    fun testCallbackAcrossModules() {
        createTestObject("warm-up").getName() shouldBe "warm-up"

        val callback = CountingCallback()

        modBCallCallback(callback) shouldBe "call 1"
        differentCrateCallCallback(callback) shouldBe "call 2"
        sameCrateCallCallback(callback) shouldBe "call 3"

        differentCrateCallCallback(callback) shouldBe "call 4"
        modBCallCallback(callback) shouldBe "call 5"
        sameCrateCallCallback(callback) shouldBe "call 6"
    }

    // `ModACallback` is declared by `module_a`, so only its library has the function setting the
    // vtable. The libraries of `rust_common` and `module_b` must be skipped.
    @Test
    fun testModuleLocalCallback() {
        modACallOwnCallback(object : ModACallback {
            override fun callback() = "own"
        }) shouldBe "own"
    }

    private class CountingCallback : TestCallback {
        private var calls = 0
        override fun callback(): String = "call ${++calls}"
    }
}
