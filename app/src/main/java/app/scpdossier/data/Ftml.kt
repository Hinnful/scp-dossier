package app.scpdossier.data

/** The site's own markup engine, compiled for the phone. Source: native/. */
object Ftml {
    init { System.loadLibrary("ftmljni") }
    @JvmStatic external fun render(input: ByteArray): ByteArray
}
