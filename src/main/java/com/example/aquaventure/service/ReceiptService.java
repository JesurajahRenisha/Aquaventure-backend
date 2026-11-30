package com.example.aquaventure.service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import com.example.aquaventure.entity.Booking;
import com.example.aquaventure.entity.BookingStatus;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.repository.spec.Specs;

/** Printable HTML receipt for ACCEPTED / COMPLETED bookings (no extra PDF dependency needed). */
@Service
public class ReceiptService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    public String render(Booking b) {
        if (b.getStatus() != BookingStatus.ACCEPTED && b.getStatus() != BookingStatus.COMPLETED) {
            throw new ConflictException("NO_RECEIPT", "Receipts are available for accepted and completed bookings only");
        }
        var slot = b.getLessonSlot();
        var lesson = slot.getLesson();
        var location = slot.getLocation() != null ? slot.getLocation() : lesson.getLocation();
        BigDecimal unit = lesson.getPrice();
        String issued = java.time.Instant.now().atZone(Specs.ZONE).format(DATE_TIME);
        return """
                <!doctype html>
                <html lang="en"><head><meta charset="utf-8"><title>Receipt %s</title>
                <style>
                  body{font-family:Inter,Segoe UI,Arial,sans-serif;background:#F5F7FB;color:#0B1F3A;margin:0;padding:32px}
                  .card{max-width:640px;margin:0 auto;background:#fff;border-radius:16px;padding:32px;box-shadow:0 4px 24px rgba(11,31,58,.08)}
                  .head{display:flex;justify-content:space-between;align-items:flex-start;border-bottom:2px solid #E6ECF5;padding-bottom:16px}
                  .brand{font-size:24px;font-weight:700;color:#1A73E8}.muted{color:#5B6B82;font-size:14px}
                  table{width:100%%;border-collapse:collapse;margin-top:20px}td{padding:8px 0;font-size:15px}td:last-child{text-align:right}
                  .total td{border-top:2px solid #E6ECF5;font-weight:700;font-size:18px;padding-top:14px}
                  .badge{display:inline-block;padding:4px 12px;border-radius:999px;background:#E7F6EC;color:#15803D;font-size:13px;font-weight:600}
                  button{margin-top:24px;background:#1A73E8;color:#fff;border:0;border-radius:10px;padding:10px 18px;font-size:14px;cursor:pointer}
                  @media print{button{display:none}body{background:#fff;padding:0}.card{box-shadow:none}}
                </style></head><body><div class="card">
                <div class="head"><div><div class="brand">AquaVenture</div><div class="muted">Surf lesson receipt</div></div>
                <div style="text-align:right"><div style="font-weight:700">%s</div><div class="muted">Issued %s</div>
                <div style="margin-top:6px"><span class="badge">%s</span></div></div></div>
                <table>
                <tr><td class="muted">Surfer</td><td>%s</td></tr>
                <tr><td class="muted">Surf school</td><td>%s</td></tr>
                <tr><td class="muted">Lesson</td><td>%s</td></tr>
                <tr><td class="muted">Location</td><td>%s</td></tr>
                <tr><td class="muted">Date &amp; time</td><td>%s, %s – %s</td></tr>
                <tr><td class="muted">Instructor</td><td>%s</td></tr>
                <tr><td class="muted">Participants</td><td>%d × %s</td></tr>
                <tr class="total"><td>Total</td><td>%s</td></tr>
                </table>
                <p class="muted" style="margin-top:20px">Payment is made directly to the surf school. Thank you for surfing with AquaVenture!</p>
                <button onclick="window.print()">Print / Save as PDF</button>
                </div></body></html>
                """.formatted(
                esc(b.getBookingRef()), esc(b.getBookingRef()), issued, b.getStatus().name().charAt(0)
                        + b.getStatus().name().substring(1).toLowerCase(),
                esc((b.getSurfer().getFirstname() + " " + b.getSurfer().getLastname()).trim()),
                esc(b.getSchool().getName()), esc(lesson.getTitle()), esc(location != null ? location.getName() : "—"),
                slot.getStartTime().atZone(Specs.ZONE).format(DATE), slot.getStartTime().atZone(Specs.ZONE).format(TIME),
                slot.getEndTime().atZone(Specs.ZONE).format(TIME), esc(b.getInstructor().getName()),
                b.getParticipants(), money(unit, b.getCurrency().name()), money(b.getTotalPrice(), b.getCurrency().name()));
    }

    private static String money(BigDecimal amount, String currency) {
        return currency + " " + NumberFormat.getIntegerInstance(Locale.US).format(amount);
    }

    private static String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }
}
