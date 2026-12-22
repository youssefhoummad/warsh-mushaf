package ma.warsh.mushaf

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color

/**
 * الشاشة الرئيسية الجديدة: نوافذ التطبيق السابق نفسها + شريطه، وصفحات هذا المشروع كما هي.
 * إن لم تكن الحزمة مثبتة تُحوِّل إلى شاشة التثبيت في MainActivity.
 */
class ComposeMushafActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!MushafPack.isInstalled(this)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        val prefs = getSharedPreferences("mushaf", MODE_PRIVATE)
        val start = prefs.getInt("last_page", 1)
        Thread {
            val pages = MushafRepository.loadPages(this)
            val surahs = MushafRepository.loadSurahs(this)
            val hizbs = MushafRepository.loadHizbs(this)
            val meta = MushafRepository.loadPageMeta(this)
            runOnUiThread {
                setContent {
                    MaterialTheme {
                        // لون الخلفية يتبع المظهر المحفوظ، حتى لا يظهر شريط فاتح تحت الواجهة الداكنة.
                        Surface(color = if (themeIsDark(this@ComposeMushafActivity)) Color(0xFF1D1C1B) else Color(0xFFFDFBF7)) {
                            ComposeMushaf(
                                pages = pages,
                                surahs = surahs,
                                hizbs = hizbs,
                                pageMeta = meta,
                                initialPage = start,
                                onPageSelected = { p -> getSharedPreferences("mushaf", MODE_PRIVATE).edit().putInt("last_page", p).apply() },
                            )
                        }
                    }
                }
            }
        }.start()
    }
}
