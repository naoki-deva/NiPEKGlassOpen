package glass.nipek.open

import android.os.Trace

internal inline fun <T> traceGlass(section: String, block: () -> T): T {
    if (!Trace.isEnabled()) return block()
    Trace.beginSection(section)
    return try {
        block()
    } finally {
        Trace.endSection()
    }
}
