package es.yer.llamadas;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.telecom.Call;
import android.telecom.CallScreeningService;
import android.telecom.TelecomManager;

/**
 * Decide qué hacer con cada llamada entrante:
 * contactos y el número del asistente suenan; el resto se rechaza (y el operador lo desvía).
 */
public class ScreeningService extends CallScreeningService {
    static final String CHANNEL = "filtradas";
    static final long INSIST_MS = 3 * 60 * 1000L;

    @Override
    public void onScreenCall(Call.Details d) {
        boolean answered = false;
        try {
            if (d.getCallDirection() != Call.Details.DIRECTION_INCOMING) {
                allow(d);
                answered = true;
                return;
            }
            SharedPreferences p = Store.prefs(this);
            Uri h = d.getHandle();
            String num = h == null ? "" : h.getSchemeSpecificPart();
            if (num == null) num = "";
            boolean hidden = num.trim().isEmpty() || d.getHandlePresentation() != TelecomManager.PRESENTATION_ALLOWED;

            if (!p.getBoolean("enabled", true)) {
                allow(d);
                answered = true;
                return;
            }
            // sin acceso a contactos no rechazamos nada: no podemos saber si es alguien conocido
            if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                allow(d);
                answered = true;
                Store.add(this, hidden ? "" : num, "noperm");
                return;
            }
            if (hidden && !p.getBoolean("hidden", true)) {
                allow(d);
                answered = true;
                return;
            }
            if (!hidden) {
                String ai = p.getString("aiNumber", "");
                if (!Store.digits(ai).isEmpty() && Store.digits(ai).equals(Store.digits(num))) {
                    allow(d);
                    answered = true;
                    return;
                }
                if (isContact(num)) {
                    allow(d);
                    answered = true;
                    return;
                }
                if (p.getBoolean("insist", true) && Store.rejectedWithin(this, num, INSIST_MS)) {
                    allow(d);
                    answered = true;
                    Store.add(this, num, "insist");
                    notifyUser("Insiste: le dejo sonar", pretty(num));
                    return;
                }
            }
            respondToCall(d, new CallResponse.Builder()
                    .setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipCallLog(false)
                    .setSkipNotification(true)
                    .build());
            answered = true;
            Store.add(this, hidden ? "" : num, "rejected");
            String ai = p.getString("aiNumber", "");
            notifyUser(ai.isEmpty() ? "Desconocido rechazado" : "Desconocido: lo atiende el asistente",
                    hidden ? "Número oculto" : pretty(num));
        } catch (Exception e) {
            if (!answered) allow(d);
        }
    }

    private void allow(Call.Details d) {
        respondToCall(d, new CallResponse.Builder().build());
    }

    private boolean isContact(String num) {
        Uri u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(num));
        try (Cursor c = getContentResolver().query(u, new String[]{ContactsContract.PhoneLookup._ID}, null, null, null)) {
            return c != null && c.moveToFirst();
        } catch (Exception e) {
            return true; // ante la duda, que suene
        }
    }

    static String pretty(String num) {
        String d = num.replaceAll("[^0-9+]", "");
        if (d.startsWith("+34") && d.length() == 12) d = d.substring(3);
        if (d.length() == 9) return d.substring(0, 3) + " " + d.substring(3, 5) + " " + d.substring(5, 7) + " " + d.substring(7);
        return num;
    }

    private void notifyUser(String title, String text) {
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm == null) return;
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_DEFAULT));
            Intent open = new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            Notification n = new Notification.Builder(this, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                    .build();
            nm.notify((int) (System.currentTimeMillis() % 100000), n);
        } catch (Exception ignored) {
        }
    }
}
