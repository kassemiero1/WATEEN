package com.wateen.shared
import com.wateen.shared.band.*
import java.io.File
import kotlin.test.*
/** Second, heart rate, step counter, activity, motion flag, movement, temperature: a plain local table. */
class StepTrial { @Test fun go() {
    val bk = File(System.getenv("TRIAL_BK")); val o = File(System.getenv("TRIAL"), "raw.csv").bufferedWriter()
    RecordCodec.merge(bk.resolve("band").listFiles()!!.filter { it.name.startsWith("records-") }.sortedBy { it.name }.flatMap { RecordCodec.decode(it.readBytes()) }).forEach { r -> o.write("${r.time.t.toLong()},${r.bpm ?: ""},${r.steps ?: ""},${r.activity ?: ""},${r.motion?.raw ?: ""},${r.accel?.let { "%.4f".format(it) } ?: ""},${r.skinTemp ?: ""},${r.rr.size}\n") }
    o.close(); println("took ok") } }
