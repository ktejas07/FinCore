package com.fincore.notification;

import org.springframework.stereotype.Component;

/**
 * Spring component that builds branded HTML email bodies for outbound SMTP messages.
 *
 * <p><b>Previous Flow:</b> Called by {@link NotificationService#executeDelivery} when sending
 * an email via {@link SmtpEmailProvider}.
 *
 * <p><b>Current Responsibility:</b> Renders a table-based inline-styled HTML email (broadly
 * compatible with email clients like Gmail/Outlook) with event-type color badges. Crucially
 * escapes user/dynamic text via {@link #escapeHtml} before injecting it into HTML to prevent
 * HTML injection / XSS in mail clients.
 *
 * <p><b>Next Flow:</b> Returns the rendered HTML string to {@link NotificationService#executeDelivery},
 * which passes both plain text and HTML bodies to {@link SmtpEmailProvider#send}.
 */
@Component
public class EmailTemplateBuilder {

    // Builds the full HTML email with a color-coded badge based on eventType and escaped text.
    public String buildHtml(String subject, String messageBody, String eventType) {
        // Escape dynamic values before interpolation to prevent HTML/script injection.
        String safeSubject = escapeHtml(subject);
        String safeBody = escapeHtml(messageBody).replace("\n", "<br/>");
        String badgeColor = switch (eventType) {
            case "OTP" -> "#7b1fa2";
            case "SECURITY_ALERT" -> "#c62828";
            case "ACCOUNT_ALERT" -> "#1565c0";
            default -> "#00695c";
        };

        return """
            <!doctype html>
            <html>
            <body style="margin:0;padding:0;background:#f3f5fb;font-family:Segoe UI,Arial,sans-serif;color:#1a2238;">
              <table width="100%%" cellpadding="0" cellspacing="0" style="padding:24px 12px;">
                <tr>
                  <td align="center">
                    <table width="560" cellpadding="0" cellspacing="0" style="background:#ffffff;border-radius:14px;overflow:hidden;border:1px solid #e2e8f0;">
                      <tr>
                        <td style="background:linear-gradient(135deg,#0f172a,#312e81);padding:20px 28px;color:#ffffff;">
                          <div style="font-size:18px;font-weight:800;letter-spacing:0.06em;">FINCORE</div>
                          <div style="font-size:11px;color:#c7d2fe;margin-top:2px;">DIGITAL BANKING &bull; SECURITY &amp; ALERTS</div>
                        </td>
                      </tr>
                      <tr>
                        <td style="padding:26px 28px;">
                          <span style="display:inline-block;background:%s;color:#ffffff;font-size:10px;font-weight:700;padding:3px 10px;border-radius:999px;letter-spacing:0.04em;">%s</span>
                          <h2 style="margin:14px 0 10px 0;font-size:19px;color:#0f172a;">%s</h2>
                          <p style="margin:0;font-size:14px;line-height:1.65;color:#334155;">%s</p>
                          <div style="margin-top:22px;padding:12px 14px;background:#f8fafc;border-left:4px solid #7b1fa2;font-size:12px;color:#475569;">
                            <strong>Security Reminder:</strong> FinCore will never ask you to share your OTP, password, or card PIN over a call or message.
                          </div>
                        </td>
                      </tr>
                      <tr>
                        <td style="padding:14px 28px;background:#f8fafc;border-top:1px solid #e2e8f0;font-size:11px;color:#64748b;">
                          This is an automated message from FinCore Digital Banking (Simulated Educational Platform).
                        </td>
                      </tr>
                    </table>
                  </td>
                </tr>
              </table>
            </body>
            </html>
            """.formatted(badgeColor, escapeHtml(eventType), safeSubject, safeBody);
    }

    // Escapes HTML special characters so dynamic content is rendered strictly as text.
    private String escapeHtml(String input) {
        if (input == null) return "";
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
