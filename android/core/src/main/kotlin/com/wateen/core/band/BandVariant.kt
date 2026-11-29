package com.wateen.core.band

// Whoop 5.0 or Whoop MG, ported from WateenCore/Band/BandVariant.swift.
// Both use the same fd4b0001 service, hello and framing; the MG adds the ECG
// clasp. Signals (NOOP docs/PROTOCOL_WHOOP5.md, OpenStrap Gen5HelloInfo):
//   Device Information model (0x2A24) "MG"             -> MG
//   Device Information serial (0x2A25) prefix "5AM"    -> MG, "5AG" -> 5.0
//   Device Information hardware (0x2A27) has "WG50"    -> 5.0
//   GET_HELLO revision 1, u32 at body 87 ("optical")   -> 0..37 MG, 48..85 5.0
// A missing signal never proves "not MG"; conflicting signals mean unknown.

enum class BandVariant(val displayName: String) {
    WHOOP5("Whoop 5.0"), MG("Whoop MG"), UNKNOWN("Whoop");

    val hasECG: Boolean get() = this == MG
}

class BandVariantDetector {
    enum class Vote { WHOOP5, MG }

    var model: Vote? = null; private set
    var serial: Vote? = null; private set
    var hardware: Vote? = null; private set
    var hello: Vote? = null; private set

    fun modelNumber(raw: String?) {
        val s = raw?.trim()?.uppercase().orEmpty()
        if (s.isEmpty()) return
        // A 5.0's model string isn't documented, so it never votes 5.0.
        if (s == "MG" || s.endsWith(" MG") || s.startsWith("MG ") || s.contains("WHOOP MG")) model = Vote.MG
    }

    fun serialNumber(raw: String?) {
        val s = raw?.trim()?.uppercase() ?: return
        if (s.startsWith("5AM")) serial = Vote.MG else if (s.startsWith("5AG")) serial = Vote.WHOOP5
    }

    /** No MG hardware token is known, so this only ever votes 5.0. */
    fun hardwareRevision(raw: String?) {
        if (raw != null && raw.uppercase().contains("WG50")) hardware = Vote.WHOOP5
    }

    fun helloInfo(h: HelloInfo) {
        val o = h.opticalDiscriminator ?: return
        if (h.revision != 1) return
        if (o in 0L..37L) hello = Vote.MG else if (o in 48L..85L) hello = Vote.WHOOP5
    }

    val votes: List<Vote> get() = listOfNotNull(model, serial, hardware, hello)

    /** MG or 5.0 only when every signal that spoke agrees. */
    val variant: BandVariant
        get() = when (votes.toSet()) {
            setOf(Vote.MG) -> BandVariant.MG
            setOf(Vote.WHOOP5) -> BandVariant.WHOOP5
            else -> BandVariant.UNKNOWN
        }

    /** Short, identifier-free reasons, for the test report. */
    val evidence: List<String>
        get() = buildList {
            model?.let { add("model: ${if (it == Vote.MG) "MG" else "5.0"}") }
            serial?.let { add("serial prefix: ${if (it == Vote.MG) "5AM" else "5AG"}") }
            hardware?.let { add("hardware: ${if (it == Vote.MG) "MG" else "WG50"}") }
            hello?.let { add("hello optical id: ${if (it == Vote.MG) "MG range" else "5.0 range"}") }
        }
}
