package com.samusic.desktop.play

import com.samusic.app.data.TrackLog
import com.sun.jna.Function
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.geom.Rectangle2D
import java.awt.image.BufferedImage
import javax.swing.SwingUtilities

/**
 * Windows only: when the app is minimised, hovering its taskbar button shows previous / play-pause / next
 * under the thumbnail (the taskbar's thumbnail toolbar). Done with the shell's ITaskbarList3 through JNA,
 * and a hook on the window procedure to receive the button clicks.
 */
object TaskbarControls {
    private const val PREV = 1
    private const val TOGGLE = 2
    private const val NEXT = 3

    private interface U32 : StdCallLibrary {
        fun CreateIconFromResourceEx(bits: ByteArray, size: Int, icon: Int, version: Int, cx: Int, cy: Int, flags: Int): Pointer?
        fun RegisterWindowMessageW(name: WString): Int
    }

    @Structure.FieldOrder("dwMask", "iId", "iBitmap", "hIcon", "szTip", "dwFlags")
    class ThumbButton : Structure() {
        @JvmField var dwMask = 0
        @JvmField var iId = 0
        @JvmField var iBitmap = 0
        @JvmField var hIcon: Pointer? = null
        @JvmField var szTip = CharArray(260)
        @JvmField var dwFlags = 0
        fun set(id: Int, icon: Pointer?, tip: String) {
            dwMask = 2 or 4 or 8 // icon, tooltip, flags
            iId = id; hIcon = icon; dwFlags = 0
            szTip = CharArray(260).also { tip.take(259).toCharArray().copyInto(it) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false
    private var obj: Pointer? = null
    private var hwnd: WinDef.HWND? = null
    private var added = false
    private var oldProc: Pointer? = null
    private var proc: WinUser.WindowProc? = null // kept so it is never collected while hooked
    private var created = 0
    private lateinit var iconPrev: Pointer
    private lateinit var iconNext: Pointer
    private lateinit var iconPlay: Pointer
    private lateinit var iconPause: Pointer
    private lateinit var u32: U32

    fun install(window: java.awt.Window) {
        if (started || !System.getProperty("os.name").orEmpty().startsWith("Windows")) return
        started = true
        SwingUtilities.invokeLater {
            runCatching { setup(window) }.onFailure { TrackLog.w("Taskbar", "no taskbar controls: ${it.message}"); log("setup failed: $it") }
        }
    }

    private fun log(m: String) { runCatching { java.io.File(com.samusic.desktop.AppDirs.cache, "taskbar.log").appendText("${java.time.LocalTime.now()} $m\n") } }

    private fun call(index: Int, vararg args: Any?): Int {
        val o = obj ?: return -1
        val vtbl = o.getPointer(0)
        return Function.getFunction(vtbl.getPointer(index.toLong() * Native.POINTER_SIZE)).invokeInt(arrayOf<Any?>(o, *args))
    }

    private fun setup(window: java.awt.Window) {
        u32 = Native.load("user32", U32::class.java, W32APIOptions.DEFAULT_OPTIONS)
        hwnd = WinDef.HWND(Pointer.createConstant(Native.getComponentID(window)))
        Ole32.INSTANCE.CoInitializeEx(null, 2)
        val ppv = PointerByReference()
        val hr = Ole32.INSTANCE.CoCreateInstance(Guid.CLSID("56FDF344-FD6D-11d0-958A-006097C9A090"), null, 1, Guid.IID("EA1AFB91-9E28-4B86-90E9-9E9F8A5EEFAF"), ppv).toInt()
        if (hr != 0) error("taskbar unavailable (0x${hr.toString(16)})")
        obj = ppv.value
        call(3) // HrInit
        iconPrev = icon { prev(it) }; iconNext = icon { next(it) }; iconPlay = icon { play(it) }; iconPause = icon { pause(it) }
        created = u32.RegisterWindowMessageW(WString("TaskbarButtonCreated"))

        proc = WinUser.WindowProc { h, msg, wp, lp ->
            if (msg == created) { addButtons() }
            if (msg == 0x0111 && ((wp.toInt() shr 16) and 0xFFFF) == 0x1800) {
                when (wp.toInt() and 0xFFFF) {
                    PREV -> Player.previous()
                    TOGGLE -> Player.toggle()
                    NEXT -> Player.next()
                }
                WinDef.LRESULT(0)
            } else User32.INSTANCE.CallWindowProc(oldProc, h, msg, wp, lp)
        }
        oldProc = User32.INSTANCE.SetWindowLongPtr(hwnd, -4, com.sun.jna.CallbackReference.getFunctionPointer(proc as com.sun.jna.Callback))
        addButtons()
        // The taskbar button may not exist yet (or Explorer restarts): keep trying for a while.
        scope.launch { var n = 0; while (!added && n++ < 60) { kotlinx.coroutines.delay(1000); SwingUtilities.invokeLater { runCatching { addButtons() } } } }
        scope.launch { Player.playing.collect { on -> SwingUtilities.invokeLater { runCatching { refresh(on) } } } }
    }

    private fun addButtons() {
        if (added) return
        val b = ThumbButton().toArray(3) as Array<*>
        (b[0] as ThumbButton).set(PREV, iconPrev, "Previous")
        (b[1] as ThumbButton).set(TOGGLE, if (Player.playing.value) iconPause else iconPlay, if (Player.playing.value) "Pause" else "Play")
        (b[2] as ThumbButton).set(NEXT, iconNext, "Next")
        b.forEach { (it as ThumbButton).write() }
        val hr = call(15, hwnd, 3, (b[0] as ThumbButton).pointer) // ThumbBarAddButtons
        if (hr == 0) added = true
        log("add buttons hwnd=${hwnd} hr=0x${hr.toString(16)}")
    }

    private fun refresh(playing: Boolean) {
        if (!added) return
        val b = ThumbButton()
        b.set(TOGGLE, if (playing) iconPause else iconPlay, if (playing) "Pause" else "Play")
        b.write()
        call(16, hwnd, 1, b.pointer) // ThumbBarUpdateButtons
    }

    // ---- icons: white glyphs drawn here, handed to the shell as 32-bit icons ----

    private fun icon(draw: (java.awt.Graphics2D) -> Unit): Pointer {
        val img = BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = java.awt.Color.WHITE
        draw(g); g.dispose()
        val xor = ByteArray(32 * 32 * 4)
        for (y in 0 until 32) for (x in 0 until 32) {
            val p = img.getRGB(x, 31 - y)
            val i = (y * 32 + x) * 4
            xor[i] = p.toByte(); xor[i + 1] = (p shr 8).toByte(); xor[i + 2] = (p shr 16).toByte(); xor[i + 3] = (p ushr 24).toByte()
        }
        val head = java.nio.ByteBuffer.allocate(40).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .putInt(40).putInt(32).putInt(64).putShort(1).putShort(32).array()
        val bits = head + xor + ByteArray(128)
        return u32.CreateIconFromResourceEx(bits, bits.size, 1, 0x00030000, 32, 32, 0) ?: error("icon")
    }

    private fun tri(g: java.awt.Graphics2D, x1: Double, y1: Double, x2: Double, y2: Double, x3: Double, y3: Double) {
        g.fill(Path2D.Double().apply { moveTo(x1, y1); lineTo(x2, y2); lineTo(x3, y3); closePath() })
    }
    private fun play(g: java.awt.Graphics2D) = tri(g, 9.0, 5.0, 9.0, 27.0, 27.0, 16.0)
    private fun pause(g: java.awt.Graphics2D) { g.fill(Rectangle2D.Double(8.0, 6.0, 5.5, 20.0)); g.fill(Rectangle2D.Double(18.5, 6.0, 5.5, 20.0)) }
    private fun prev(g: java.awt.Graphics2D) { g.fill(Rectangle2D.Double(6.0, 7.0, 3.5, 18.0)); tri(g, 26.0, 7.0, 26.0, 25.0, 11.0, 16.0) }
    private fun next(g: java.awt.Graphics2D) { g.fill(Rectangle2D.Double(22.5, 7.0, 3.5, 18.0)); tri(g, 6.0, 7.0, 6.0, 25.0, 21.0, 16.0) }
}
