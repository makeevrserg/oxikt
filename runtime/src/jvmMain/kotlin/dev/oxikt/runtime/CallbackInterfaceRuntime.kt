package dev.oxikt.runtime

import com.sun.jna.NativeLibrary
import com.sun.jna.Structure

abstract class FfiConverterCallbackInterface<CallbackInterface: Any>:
    FfiConverter<CallbackInterface, Long> {
    val handleMap = UniffiHandleMap<CallbackInterface>()

    fun drop(handle: Long) {
        handleMap.remove(handle)
    }

    override fun lift(value: Long): CallbackInterface {
        return handleMap.get(value)
    }

    override fun read(buf: ByteBuffer) = lift(buf.getLong())

    override fun lower(value: CallbackInterface) = handleMap.insert(value)

    override fun allocationSize(value: CallbackInterface) = 8UL

    override fun write(value: CallbackInterface, buf: ByteBuffer) {
        buf.putLong(lower(value))
    }
}

/**
 * Keeps every callback interface vtable installed into every loaded library that links the crate
 * declaring it.
 *
 * Each Gradle module builds its own library and statically links its Rust dependencies into it, so
 * the vtable cell of a trait with foreign implementations exists once per library that links the
 * declaring crate. The Kotlin package of that crate exists once and registers its vtables only with
 * its own library. Without this registry, a Kotlin implementation passed to a function of another
 * module's library would be called through an empty cell, which aborts the process
 * ([#35](https://github.com/UbiqueInnovation/oxikt/issues/35)).
 *
 * The generated `UniffiLib` initialisers call [addLibrary] for their library and [addVtable] for
 * the vtables of their crate. Both orders work: a vtable added later is installed into the libraries
 * added so far, and a library added later gets every vtable added so far.
 *
 * One vtable can be installed into several libraries: its functions look implementations up in the
 * handle map of the declaring crate's Kotlin package, and every call to Rust gets a new handle.
 *
 * @suppress
 */
public object UniffiVtableRegistry {
    private class Vtable(
        val crate: String,
        val initSymbol: String,
        val vtable: Structure,
        val contractVersionSymbol: String,
        val contractVersion: Int,
    )

    private class LoadedLibrary(val library: NativeLibrary, val linkedCrates: Set<String>)

    // By init symbol, which is unique for every callback interface in a library.
    private val vtables = LinkedHashMap<String, Vtable>()

    // By library file, so a library that several namespaces were generated from counts once.
    private val libraries = LinkedHashMap<String, LoadedLibrary>()

    /**
     * Adds a loaded library and installs every vtable added so far whose crate it links.
     *
     * @param library the library behind the loaded JNA proxy, from `Native.getNativeLibrary(lib)`.
     *   `NativeLibrary.getInstance(name)` may open another copy of the library, and the vtables
     *   would be installed into a copy nothing calls.
     * @param linkedCrates the crates whose Rust code is linked into the library.
     */
    @Synchronized
    public fun addLibrary(library: NativeLibrary, linkedCrates: Set<String>) {
        val key = library.file?.absolutePath ?: library.name
        if (key in libraries) return
        val loaded = LoadedLibrary(library, linkedCrates)
        libraries[key] = loaded
        vtables.values.forEach { install(it, loaded) }
    }

    /**
     * Adds the vtable of a callback interface and installs it into every library added so far that
     * links [crate].
     *
     * @param crate the crate declaring the callback interface.
     * @param initSymbol the `uniffi_<crate>_fn_init_callback_vtable_<name>` function that sets it.
     * @param vtable the vtable. It must stay reachable for the rest of the process.
     * @param contractVersionSymbol the function returning the UniFFI contract version of [crate].
     * @param contractVersion the contract version the bindings of [crate] were generated for.
     */
    @Synchronized
    public fun addVtable(
        crate: String,
        initSymbol: String,
        vtable: Structure,
        contractVersionSymbol: String,
        contractVersion: Int,
    ) {
        if (initSymbol in vtables) return
        val added = Vtable(crate, initSymbol, vtable, contractVersionSymbol, contractVersion)
        vtables[initSymbol] = added
        libraries.values.forEach { install(added, it) }
    }

    private fun install(vtable: Vtable, library: LoadedLibrary) {
        // Without the crate, the library has neither the cell nor the function setting it.
        if (vtable.crate !in library.linkedCrates) return

        val contractVersion = library.library.getFunction(vtable.contractVersionSymbol).invokeInt(arrayOf())
        if (contractVersion != vtable.contractVersion) {
            throw RuntimeException(
                "UniFFI contract version mismatch for ${vtable.crate} in ${library.library.name}: try " +
                    "cleaning and rebuilding your project"
            )
        }

        // Setting the vtable the library's own namespace already set again is harmless.
        library.library.getFunction(vtable.initSymbol).invokeVoid(arrayOf<Any>(vtable.vtable))
    }
}
