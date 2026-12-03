const express = require("express");
const cors = require("cors");
const nodemailer = require("nodemailer");
require("dotenv").config();

const app = express();
app.use(cors());
app.use(express.json());

// Transporter Configuration
function createTransporter() {
  const user = process.env.EMAIL_USER;
  const pass = process.env.EMAIL_PASS;
  const host = process.env.SMTP_HOST;
  const port = process.env.SMTP_PORT ? parseInt(process.env.SMTP_PORT) : 587;
  const service = process.env.EMAIL_SERVICE || "gmail";

  if (host) {
    return nodemailer.createTransport({
      host: host,
      port: port,
      secure: port === 465,
      auth: { user, pass }
    });
  }

  return nodemailer.createTransport({
    service: service,
    auth: { user, pass }
  });
}

// GET / : Health Check
app.get("/", (req, res) => {
  res.json({
    status: "online",
    service: "FreshCart Email Microservice",
    configured: Boolean(process.env.EMAIL_USER && process.env.EMAIL_PASS),
    endpoints: [
      "POST /send-email",
      "POST /send-otp",
      "POST /send-status"
    ],
    timestamp: new Date().toISOString()
  });
});

// POST /send-email : Universal Email Dispatcher
app.post("/send-email", async (req, res) => {
  try {
    const body = req.body;
    let toEmail = body.toEmail;
    let toName = body.customerName || "Valued Customer";
    let subject = body.subject;
    let htmlContent = body.htmlContent;
    let senderName = body.senderName || process.env.SENDER_NAME || "FreshCart Express";
    let senderEmail = body.senderEmail || process.env.EMAIL_USER || "orders@freshcart.com";

    // Handle Brevo REST payload structure if forwarded directly
    if (!toEmail && body.to && Array.isArray(body.to) && body.to.length > 0) {
      toEmail = body.to[0].email;
      toName = body.to[0].name || toName;
    }
    if (!htmlContent && body.html) {
      htmlContent = body.html;
    }

    if (!toEmail || !subject || !htmlContent) {
      return res.status(400).json({
        error: "Missing required fields: toEmail, subject, and htmlContent are required."
      });
    }

    if (!process.env.EMAIL_USER || !process.env.EMAIL_PASS) {
      console.log(`[SIMULATED] Email to: ${toEmail} | Subject: ${subject}`);
      return res.json({
        success: true,
        simulated: true,
        message: "EMAIL_USER or EMAIL_PASS not set in environment variables. Simulated successfully."
      });
    }

    const transporter = createTransporter();
    const mailOptions = {
      from: `"${senderName}" <${process.env.EMAIL_USER}>`,
      to: `"${toName}" <${toEmail}>`,
      subject: subject,
      html: htmlContent
    };

    const info = await transporter.sendMail(mailOptions);
    console.log(`[SENT] Email successfully delivered to: ${toEmail} (ID: ${info.messageId})`);

    res.json({
      success: true,
      messageId: info.messageId,
      recipient: toEmail
    });
  } catch (error) {
    console.error("[ERROR] Failed to send email:", error);
    res.status(500).json({
      error: error.message || "Failed to send email"
    });
  }
});

// POST /send-otp : Branded OTP Delivery
app.post("/send-otp", async (req, res) => {
  const { toEmail, otpCode, customerName = "Valued Customer" } = req.body;
  if (!toEmail || !otpCode) {
    return res.status(400).json({ error: "toEmail and otpCode are required." });
  }

  const subject = `Your FreshCart Delivery OTP: ${otpCode}`;
  const htmlContent = `
    <div style="font-family: 'Segoe UI', Arial, sans-serif; max-width: 520px; margin: 0 auto; background: #ffffff; border-radius: 16px; overflow: hidden; border: 1px solid #e2e8f0;">
      <div style="background: linear-gradient(135deg, #16A34A, #15803D); padding: 24px; text-align: center; color: #ffffff;">
        <h1 style="margin: 0; font-size: 24px; font-weight: bold;">FreshCart Express</h1>
        <p style="margin: 4px 0 0 0; opacity: 0.9; font-size: 14px;">Instant Grocery & Farm Fresh Produce</p>
      </div>
      <div style="padding: 28px 24px; text-align: center;">
        <h2 style="color: #0f172a; margin-top: 0; font-size: 20px;">Delivery Verification Code</h2>
        <p style="color: #64748b; font-size: 14px; line-height: 1.5;">Hello <b>${customerName}</b>, here is your one-time verification code (OTP) for your grocery delivery handoff:</p>
        <div style="background: #F0FDF4; border: 2px dashed #16A34A; border-radius: 12px; padding: 16px 24px; margin: 24px auto; display: inline-block;">
          <span style="font-size: 32px; font-weight: 800; letter-spacing: 8px; color: #16A34A;">${otpCode}</span>
        </div>
        <p style="color: #94a3b8; font-size: 12px; margin-top: 16px;">Please share this OTP with your delivery partner upon arrival to confirm safe delivery.</p>
      </div>
      <div style="background: #f8fafc; padding: 16px; text-align: center; font-size: 12px; color: #94a3b8; border-top: 1px solid #e2e8f0;">
        FreshCart Karnataka • Udupi Hub • support@freshcart.com
      </div>
    </div>
  `;

  req.body.subject = subject;
  req.body.htmlContent = htmlContent;
  return app._router.handle(req, res, () => {});
});

const PORT = process.env.PORT || 3000;
app.listen(PORT, () => {
  console.log(`FreshCart Email Server running on port ${PORT}`);
});
