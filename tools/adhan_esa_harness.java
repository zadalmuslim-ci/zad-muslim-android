/* © زاد المسلم · 2026
 * هارنس قياس مستقل: بيشغّل adhan-java الحقيقي (مش إعادة تنفيذ) على جدول الهيئة المصرية للمساحة
 * ويطبع الفرق بالدقايق لكل مدينة لكل صلاة. ملف واحد، بيتشغّل بالـlauncher بتاع JDK 11+ بلا كومبايل:
 *
 *   java -cp tools/m2repo/com/batoulapps/adhan/adhan/1.2.1/adhan-1.2.1.jar \
 *        tools/adhan_esa_harness.java tools/adhan_esa_reference.tsv [tzOffsetSeconds]
 *
 * tzOffsetSeconds الافتراضي 7200 = توقيت مصر في 2026-12-13 (UTC+2). الهيئة بتنشر بالتوقيت المحلي.
 * المخرج TSV: city · prayer · esa_min · engine_min · delta_min  (engine_min من الـDate اللي المكتبة بترجّعه،
 * وهي بتقرّب للدقيقة الكاملة — فالسقف الطبيعي للمقارنة مع جدول بالدقايق هو ±١ دقيقة تقريب).
 */
import com.batoulapps.adhan.CalculationMethod;
import com.batoulapps.adhan.Coordinates;
import com.batoulapps.adhan.PrayerTimes;
import com.batoulapps.adhan.data.DateComponents;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

public final class adhan_esa_harness {
    private static final String[] KEYS = {"fajr", "shurouq", "dhuhr", "asr", "maghrib", "isha"};

    private static double minutes(java.util.Date d, ZoneOffset zone) {
        java.time.ZonedDateTime z = Instant.ofEpochMilli(d.getTime()).atZone(zone);
        return z.getHour() * 60 + z.getMinute() + z.getSecond() / 60.0;
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("usage: adhan_esa_harness <reference.tsv> [tzOffsetSeconds]");
            System.exit(2);
        }
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"));
        int tzSeconds = args.length > 1 ? Integer.parseInt(args[1]) : 7200;
        ZoneOffset zone = ZoneOffset.ofTotalSeconds(tzSeconds);
        List<String> lines = Files.readAllLines(Paths.get(args[0]), StandardCharsets.UTF_8);
        System.out.println("city\tprayer\tesa\tengine\tdelta");
        for (String line : lines) {
            String[] c = line.split("\t", -1);
            if (c.length < 10 || c[0].startsWith("#") || c[0].equals("city")) continue;
            String[] ymd = c[1].split("-");
            DateComponents dc = new DateComponents(
                    Integer.parseInt(ymd[0]), Integer.parseInt(ymd[1]), Integer.parseInt(ymd[2]));
            PrayerTimes pt = new PrayerTimes(
                    new Coordinates(Double.parseDouble(c[2]), Double.parseDouble(c[3])),
                    dc, CalculationMethod.EGYPTIAN.getParameters());
            java.util.Date[] got = {pt.fajr, pt.sunrise, pt.dhuhr, pt.asr, pt.maghrib, pt.isha};
            for (int i = 0; i < 6; i++) {
                String[] hm = c[4 + i].split(":");
                int esa = Integer.parseInt(hm[0]) * 60 + Integer.parseInt(hm[1]);
                double eng = minutes(got[i], zone);
                System.out.printf("%s\t%s\t%d\t%.4f\t%+.4f%n", c[0], KEYS[i], esa, eng, eng - esa);
            }
        }
    }
}
