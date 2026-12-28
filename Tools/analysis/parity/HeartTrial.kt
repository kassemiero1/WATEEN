package com.wateen.shared
import com.wateen.shared.band.*
import java.io.File
import kotlin.test.*
/** Second, heart rate, beat gaps: a plain local table for the experiments. */
class HeartTrial { @Test fun go() {
    val bk = File(System.getenv("TRIAL_BK")); val o = File(System.getenv("TRIAL"), "beats.csv").bufferedWriter()
    RecordCodec.merge(bk.resolve("band").listFiles()!!.filter { it.name.startsWith("records-") }.sortedBy { it.name }.flatMap { RecordCodec.decode(it.readBytes()) }).forEach { r -> o.write("${r.time.t.toLong()},${r.bpm ?: ""},${r.rr.joinToString(" ") { "%.0f".format(it) }}\n") }
    o.close(); println("took ok") } }
