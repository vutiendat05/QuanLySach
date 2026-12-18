package com.example.quanlysach.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.*
import javax.mail.*
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage

object MailHelper {

    private const val USER = "datdeptrai34hd@gmail.com"
    private const val PASS = "jtzgdphxaewlpsnc"

    private const val ADMIN_EMAIL = "datdeptrai34hd@gmail.com"

    fun sendOTP(toEmail: String, otpCode: String) {
        val cleanPass = PASS.replace(" ", "").trim()

        val props = Properties().apply {
            put("mail.smtp.host", "smtp.gmail.com")
            put("mail.smtp.port", "587")
            put("mail.smtp.auth", "true")
            put("mail.smtp.starttls.enable", "true")
            put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3")
            put("mail.smtp.ssl.trust", "smtp.gmail.com")
            put("mail.smtp.connectiontimeout", "10000")
            put("mail.smtp.timeout", "10000")
        }

        val session = Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication {
                return PasswordAuthentication(USER.trim(), cleanPass)
            }
        })

        try {
            val message = MimeMessage(session).apply {
                setFrom(InternetAddress(USER.trim(), "Nhà sách BookNode"))
                setRecipients(Message.RecipientType.TO, InternetAddress.parse(toEmail))
                subject = "Mã xác minh OTP khôi phục mật khẩu - BookNode"
                setContent("""
                    <div style="font-family: Arial, sans-serif; padding: 20px; color: #333;">
                        <h2 style="color: #2563EB;">Mã xác minh OTP - BookNode</h2>
                        <p>Xin chào,</p>
                        <p>Bạn vừa yêu cầu lấy lại mật khẩu cho tài khoản ứng dụng <b>BookNode</b>.</p>
                        <p style="font-size: 16px;">Mã OTP của bạn là:</p>
                        <div style="background: #F1F5F9; padding: 15px; text-align: center; border-radius: 8px; font-size: 28px; font-weight: bold; letter-spacing: 5px; color: #1E40AF;">
                            $otpCode
                        </div>
                        <p style="margin-top: 15px; font-size: 13px; color: #64748B;">Mã này có hiệu lực trong vòng 5 phút. Vui lòng không chia sẻ mã này cho bất kỳ ai.</p>
                    </div>
                """.trimIndent(), "text/html; charset=utf-8")
            }

            Transport.send(message)

        } catch (e: Exception) {
            e.printStackTrace()
            throw RuntimeException("Lỗi gửi mail SMTP: ${e.message}", e)
        }
    }

    /**
     * Hàm gửi báo cáo
     */
    suspend fun sendReportToAdmin(
        type: String,       // "Báo cáo" / "Chặn" / "Không quan tâm"
        reason: String,
        streamerName: String,
        streamId: String,
        reporterUsername: String
    ) = withContext(Dispatchers.IO) {
        try {
            val cleanPass = PASS.replace(" ", "").trim()

            val props = Properties().apply {
                put("mail.smtp.host", "smtp.gmail.com")
                put("mail.smtp.port", "587")
                put("mail.smtp.auth", "true")
                put("mail.smtp.starttls.enable", "true")
                put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3")
                put("mail.smtp.ssl.trust", "smtp.gmail.com")
            }

            val session = Session.getInstance(props, object : Authenticator() {
                override fun getPasswordAuthentication() =
                    PasswordAuthentication(USER.trim(), cleanPass)
            })

            val message = MimeMessage(session).apply {
                setFrom(InternetAddress(USER.trim(), "Nhà sách BookNode"))
                setRecipients(Message.RecipientType.TO, InternetAddress.parse(ADMIN_EMAIL))
                subject = "[BookNode App] $type từ người dùng"
                setText("""
                    Loại hành động : $type
                    Lý do          : $reason
                    Streamer       : $streamerName
                    Stream ID      : $streamId
                    Người báo cáo  : $reporterUsername
                    Thời gian      : ${Date()}
                """.trimIndent())
            }

            Transport.send(message)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}