package com.vocamoney.feature.bank

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Made-up notifications for "Ngân hàng Mẫu" (debug only). They cycle through a payment, a
 * salary, an OTP, an ad, a failed payment and a payment with no time, so every inbox path
 * can be tried by hand without a real bank.
 */
object MockBankSamples {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val time = DateTimeFormatter.ofPattern("HH:mm dd/MM/uuuu")

    fun next(index: Int, nowUtc: Long): String {
        val at = time.format(Instant.ofEpochMilli(nowUtc).atZone(zone))
        val ref = "MB" + (nowUtc / 1000 % 1_000_000).toString().padStart(6, '0')
        return when (index % 7) {
            0 -> "TK x1234 -85.000 VND luc $at. ND: THANH TOAN QR QUAN COM. Ma GD $ref"
            1 -> "TK x1234 -120.000 VND luc $at. ND: THANH TOAN QR CAFE VA COM. Ma GD $ref"
            2 -> "TK x1234 +15.000.000 VND luc $at. ND: LUONG THANG. Ma GD $ref"
            3 -> "Ma OTP cua quy khach la 482913. Tuyet doi khong chia se ma nay."
            4 -> "Ưu đãi hoàn tiền 50.000 VND khi thanh toán QR tại cửa hàng tiện lợi!"
            5 -> "TK x1234 giao dich -200.000 VND luc $at khong thanh cong."
            else -> "TK x1234 -50.000 VND. ND: DO XANG"
        }
    }
}
