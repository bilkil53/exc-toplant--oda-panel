package tr.com.tks.odapanel;

import java.util.List;

/** Panele (WebView) giden JSON. Kabul eden yoksa (oda kopyasında yanıtlar bilinmeyebilir) davetliler gösterilir. */
final class PanelJson {
    static String build(String room, String sub, List<Ews.Meeting> ms, boolean ok, String status, String day, long at) {
        return build(room, sub, ms, ok, status, day, at, mail -> "");
    }

    static String build(String room, String sub, List<Ews.Meeting> ms, boolean ok, String status, String day, long at,
                        java.util.function.Function<String, String> dept) {
        StringBuilder s = new StringBuilder("{\"room\":").append(q(room)).append(",\"sub\":").append(q(sub))
                .append(",\"ok\":").append(ok).append(",\"status\":").append(q(status))
                .append(",\"day\":").append(q(day)).append(",\"at\":").append(at);
        if (ms != null) {
            s.append(",\"meetings\":[");
            for (int i = 0; i < ms.size(); i++) {
                Ews.Meeting m = ms.get(i);
                boolean acc = !m.accepted.isEmpty();
                List<String> k = m.isPrivate ? java.util.Collections.<String>emptyList() : acc ? m.accepted : m.invited;
                List<String> km = acc ? m.acceptedMail : m.invitedMail;
                if (i > 0) s.append(',');
                s.append("{\"s\":").append(m.start).append(",\"e\":").append(m.end)
                        .append(",\"t\":").append(q(m.isPrivate ? "" : m.subject))
                        .append(",\"o\":").append(q(m.isPrivate ? "" : m.organizerInitials))
                        .append(",\"on\":").append(q(m.isPrivate ? "" : m.organizer))
                        .append(",\"od\":").append(q(m.isPrivate ? "" : dept.apply(m.organizerAddr)))
                        .append(",\"dk\":[");
                for (int j = 0; j < k.size(); j++)
                    s.append(j > 0 ? "," : "").append(q(j < km.size() ? dept.apply(km.get(j)) : ""));
                s.append(']')
                        .append(",\"p\":").append(m.isPrivate).append(",\"kind\":").append(q(acc ? "accepted" : "invited"))
                        .append(",\"k\":[");
                for (int j = 0; j < k.size(); j++) s.append(j > 0 ? "," : "").append(q(k.get(j)));
                s.append("]}");
            }
            s.append(']');
        }
        return s.append('}').toString();
    }

    static String q(String v) {
        if (v == null) return "null";
        StringBuilder s = new StringBuilder("\"");
        for (char c : v.toCharArray()) {
            if (c == '"' || c == '\\') s.append('\\').append(c);
            else if (c < 0x20 || c == 0x2028 || c == 0x2029 || c == '<') s.append(String.format(java.util.Locale.ROOT, "\\u%04x", (int) c));
            else s.append(c);
        }
        return s.append('"').toString();
    }
}
