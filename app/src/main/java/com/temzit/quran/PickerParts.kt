package com.temzit.quran

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.LocalPalette
import com.temzit.quran.oldui.westernNumber

/**
 * الأجزاء المشتركة بين نافذة الصفحة و نافذة الحزب: فوق اسم السورة ف الزخرفة و سطر البداية
 * (سطرين على الأكثر)، و تحت رقم الآية و رقم الصفحة. نافذة وحدة كتبدل = الجوج كيتبدلو معاها.
 */
@Composable
internal fun PickerTop(surahName: String, surahNumber: Int, opening: String, font: FontFamily?) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxWidth()) {
        SurahNameText(surahName, surahNumber, color = pal.accent, fontSize = 18.sp,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        // سطرين على الأكثر، و البلاصة ديال السطرين محجوزة دايما: بعض الأحزاب كيتلو واحد السطر
        // و بعضهم جوج، و بلا الحجز كان الدولاب كيتزحزح من حزب لحزب (عيب بلغ بيه المستخدم).
        // 36sp × 2 = 72sp فوق بعضهم، بالضبط قد سطرين.
        // قاعدة المستخدم: السطرين محجوزين، donc النص كيتكتب كامل و الرسم هو اللي كيعمّر السطرين
        // كيما هو، و «…» كتزيد غير إلا بقى نص ما دخلش. (قبل كان قطع على 120 حرف، فكان
        // كيتقطع ف وسط الكلمة و كيخلي سطر وحد.)
        val twoLines = with(LocalDensity.current) { (36.sp * 2).toDp() }
        Text(opening,
            modifier = Modifier.fillMaxWidth().heightIn(min = twoLines).padding(top = 2.dp),
            color = pal.strong, fontSize = 22.sp, lineHeight = 36.sp,
            fontFamily = AppType.quran(font), textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** تحت النافذتين: رقم الآية و رقم الصفحة ف سطر واحد. */
@Composable
internal fun PickerBottom(ayah: Int, page: Int) {
    val pal = LocalPalette.current
    Text(
        "الآية ${westernNumber(ayah)} - صفحة ${westernNumber(page)}",
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        color = pal.muted, fontSize = 15.sp, fontFamily = AppType.ui, textAlign = TextAlign.Center,
    )
}
