package com.temzit.quran.compose

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import com.temzit.quran.MushafPageView

/**
 * Proof host: Compose في وحدة التطبيق نفسها، والصفحة تُرسم بـ MushafPageView كما هي عبر AndroidView.
 * هذا ليس شاشة الاستعمال بعد؛ هو المسار الذي تُنقل عليه نوافذ التطبيق السابق حرفيا.
 */
class ComposeReaderHost : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFFDFBF7)) {
                    PageHost()
                }
            }
        }
    }
}

@Composable
private fun PageHost() {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx -> MushafPageView(ctx) },
        update = { /* setPage يبقى كما هو في MainActivity، بلا أي تغيير في الرسم */ }
    )
}
