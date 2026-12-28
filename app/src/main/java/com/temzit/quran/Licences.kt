package com.temzit.quran

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.CloseGlyph
import com.temzit.quran.oldui.LocalPalette

/**
 * صفحة التراخيص: نص اتفاقية مجمع الملك فهد الذي يجيء مع خطوط المصحف، حرفا بحرف.
 *
 * الخطوط الخمسون QCF4 Warsh منشورة من مجمع الملك فهد لطباعة المصحف الشريف، وهي هنا كما نُشرت:
 * لا تُجزَّأ ولا تُحوَّل ولا تُعاد تسميتها. نص الاتفاقية محفوظ حرفيا في assets/kfgqpc-eula.txt
 * حتى يبقى الإذن ظاهرا بجانب الخطوط التي يغطيها.
 */
@Composable
internal fun LicencesWindow(onClose: () -> Unit) {
    val pal = LocalPalette.current
    val context = LocalContext.current
    val eula = remember {
        runCatching { context.assets.open("kfgqpc-eula.txt").bufferedReader().use { it.readText() } }.getOrDefault("")
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
        // الرأس ثابت، والنص وحده يتمرر تحته.
        Box(Modifier.fillMaxWidth().height(58.dp)) {
            Text("التراخيص", Modifier.align(Alignment.Center), color = pal.gold, fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui)
            Box(Modifier.align(Alignment.CenterEnd).size(44.dp).clip(CircleShape).clickable { onClose() },
                contentAlignment = Alignment.Center) {
                CloseGlyph(pal.strong, Modifier.size(22.dp))
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            Text("خطوط مصحف ورش - مجمع الملك فهد", color = pal.strong, fontSize = 18.sp, fontFamily = AppType.ui)
            Text(eula, color = pal.ink, fontSize = 13.sp, lineHeight = 21.sp,
                modifier = Modifier.padding(top = 10.dp))
            // تفسير الآية: نص خارجي كيتجاب وقت الضغط، ماشي محفوظ ف التطبيق.
            Spacer(Modifier.height(18.dp))
            Text("تفسير الآية - quranpedia.net", color = pal.strong, fontSize = 18.sp, fontFamily = AppType.ui)
            Text(
                "نص «التيسير في أحاديث التفسير» لمحمد المكي الناصري من موقع quranpedia.net، يُجلب عند الطلب وقت الضغط على زر التفسير ولا يُحفظ في التطبيق ولا يأتي معه.",
                color = pal.ink, fontSize = 13.sp, lineHeight = 21.sp,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}
