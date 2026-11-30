package com.local.hihuagent.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.local.hihuagent.ui.theme.BrandTitleTextStyle
import com.local.hihuagent.ui.theme.ChatTextStyle
import com.local.hihuagent.ui.theme.MenuLabelTextStyle

/**
 * Layar blokir monokrom saat tanda tangan APK tidak cocok dengan sertifikat
 * resmi. Dipakai oleh integrity guard di MainActivity.
 */
@Composable
fun TamperedScreen() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0B0C))
            .padding(horizontal = 32.dp),
    ) {
        Text(
            text = "HiHu Agent",
            style = BrandTitleTextStyle,
            color = Color(0xFFF5F5F5),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(top = 18.dp),
        ) {
            Text(
                text = "Integritas aplikasi tidak valid",
                style = ChatTextStyle,
                color = Color(0xFFF5F5F5),
                textAlign = TextAlign.Center,
            )
            Text(
                text = "APK ini sudah dimodifikasi atau ditandatangani ulang. " +
                    "Pasang kembali APK resmi dari sumber aslinya.",
                style = MenuLabelTextStyle,
                color = Color(0xFF9B9B9F),
                textAlign = TextAlign.Center,
            )
        }
    }
}