package tr.com.tks.odapanel;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** EWS SOAP istek üretimi ve yanıt ayrıştırma. Ağdan bağımsız, birim testli. */
public final class Ews {
    static final String T = "http://schemas.microsoft.com/exchange/services/2006/types";
    static final String M = "http://schemas.microsoft.com/exchange/services/2006/messages";

    public static final class Meeting {
        public long start, end;
        public String subject = "", organizer = "", organizerInitials = "", organizerAddr = "";
        public boolean isPrivate;
        public final List<String> accepted = new ArrayList<>(), invited = new ArrayList<>();
        /** accepted/invited ile aynı sırada e-postalar ("" = bilinmiyor). Aynı adlı iki kişi karışmasın diye ada değil sıraya bağlı. */
        public final List<String> acceptedMail = new ArrayList<>(), invitedMail = new ArrayList<>();
        /** Tanılama: süzmeden önceki katılımcı sayısı ve yanıt türleri (isim içermez). */
        public int rawAttendees, displayNames;
        /** Tanılama: ham katılımcıların türü (oda/düzenleyen/diğer) — isim yok. */
        public final List<String> rawKinds = new ArrayList<>();
        public final Map<String, Integer> responses = new java.util.TreeMap<>();
    }

    public static final class EwsException extends Exception {
        private static final long serialVersionUID = 1L;
        public final String code;
        EwsException(String code) { super("EWS hata: " + code); this.code = code; }
    }

    private static String env(String body) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                + "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " xmlns:t=\"" + T + "\" xmlns:m=\"" + M + "\">"
                + "<soap:Header><t:RequestServerVersion Version=\"Exchange2016\"/></soap:Header>"
                + "<soap:Body>" + body + "</soap:Body></soap:Envelope>";
    }

    public static String findItem(String room, Instant from, Instant to) {
        return env("<m:FindItem Traversal=\"Shallow\"><m:ItemShape><t:BaseShape>IdOnly</t:BaseShape></m:ItemShape>"
                + "<m:CalendarView MaxEntriesReturned=\"200\" StartDate=\"" + from + "\" EndDate=\"" + to + "\"/>"
                + "<m:ParentFolderIds><t:DistinguishedFolderId Id=\"calendar\"><t:Mailbox><t:EmailAddress>"
                + xml(room) + "</t:EmailAddress></t:Mailbox></t:DistinguishedFolderId></m:ParentFolderIds></m:FindItem>");
    }

    public static String getItem(List<String> ids) {
        StringBuilder s = new StringBuilder();
        for (String id : ids) s.append("<t:ItemId Id=\"").append(xml(id)).append("\"/>");
        return env("<m:GetItem><m:ItemShape><t:BaseShape>IdOnly</t:BaseShape><t:AdditionalProperties>"
                + f("item:Subject") + f("item:Sensitivity") + f("item:DisplayTo") + f("item:DisplayCc") + f("calendar:Start") + f("calendar:End")
                + f("calendar:Organizer") + f("calendar:IsCancelled")
                + f("calendar:AppointmentState")
                + f("calendar:RequiredAttendees") + f("calendar:OptionalAttendees")
                + "</t:AdditionalProperties></m:ItemShape><m:ItemIds>" + s + "</m:ItemIds></m:GetItem>");
    }

    /** Adres defterinde (GAL) kişiyi arar; yalnızca okuma. */
    /** Toplantı iptal mi? İşaret ya da durum biti (4 = iptal). "Boş" (Free) görünen gerçek toplantılar GİZLENMEZ. */
    static boolean isCancelled(Element it) {
        if ("true".equalsIgnoreCase(text(it, "IsCancelled"))) return true;
        try {
            String st = text(it, "AppointmentState");
            if (!st.isEmpty() && (Integer.parseInt(st) & 4) != 0) return true;
        } catch (NumberFormatException ignored) { }
        return false;
    }

    /** smtp adresi ya da Exchange iç adresi (/o=...) ile adres defteri araması. */
    public static String resolveNames(String addr) {
        String entry = addr.contains("@") ? "smtp:" + addr : addr;
        return env("<m:ResolveNames ReturnFullContactData=\"true\" SearchScope=\"ActiveDirectory\">"
                + "<m:UnresolvedEntry>" + xml(entry) + "</m:UnresolvedEntry></m:ResolveNames>");
    }

    /**
     * {departman, ""} (unvan okunmaz). Yalnızca tek sonuç varsa ve (smtp ise) adres birebir aynıysa; aksi halde {"",""}.
     * Exchange iç adresi (/o=...) zaten tekildir; o durumda tek sonuç yeterli.
     */
    public static String[] parseContact(String xml, String addr) throws Exception {
        String[] none = {"", ""};
        Document d = parse(xml);
        NodeList res = d.getElementsByTagNameNS(T, "Resolution");
        if (res.getLength() != 1) return none;
        Element r = (Element) res.item(0);
        if (addr.contains("@")) {
            Element mb = first(r, "Mailbox");
            if (mb == null || !text(mb, "EmailAddress").equalsIgnoreCase(addr)) return none;
        }
        Element c = first(r, "Contact");
        return c == null ? none : new String[]{text(c, "Department"), ""}; // unvan istenmiyor, okunmaz
    }

    public static String parseDepartment(String xml, String mail) throws Exception { return parseContact(xml, mail)[0]; }

    public static List<String> parseFindItem(String xml) throws Exception {
        Document d = parse(xml);
        checkCodes(d);
        List<String> ids = new ArrayList<>();
        NodeList n = d.getElementsByTagNameNS(T, "ItemId");
        for (int i = 0; i < n.getLength(); i++) ids.add(((Element) n.item(i)).getAttribute("Id"));
        return ids;
    }

    /** Düzenleyen oda mı? SMTP adresi, Exchange iç adresinin (EX) son parçası ya da odanın katılımcı listesindeki adı ile. */
    static boolean isRoom(String orgMail, String orgName, String room, String roomName) {
        if (orgMail.isEmpty() && orgName.isEmpty()) return false;
        if (!orgMail.isEmpty() && orgMail.equalsIgnoreCase(room)) return true;
        String local = room.contains("@") ? room.substring(0, room.indexOf('@')).toLowerCase(Locale.ROOT) : "";
        String om = orgMail.toLowerCase(Locale.ROOT);
        if (!local.isEmpty() && om.startsWith("/o=")
                && om.matches(".*/cn=([0-9a-f]{32}-)?" + java.util.regex.Pattern.quote(local))) return true;
        return !roomName.isEmpty() && orgName.equalsIgnoreCase(roomName);
    }

    /** @param room oda adresi; katılımcı listesinden çıkarılır. */
    public static List<Meeting> parseGetItem(String xml, String room) throws Exception {
        Document d = parse(xml);
        if (d.getElementsByTagNameNS("http://schemas.xmlsoap.org/soap/envelope/", "Fault").getLength() > 0)
            throw new EwsException("SoapFault");
        NodeList codes = d.getElementsByTagNameNS(M, "ResponseCode");
        for (int i = 0; i < codes.getLength(); i++) {
            String code = codes.item(i).getTextContent();
            // Arada silinen toplantı normaldir; diğer her hata tüm yenilemeyi başarısız sayar (yanlış "müsait" göstermemek için)
            if (!"NoError".equals(code) && !"ErrorItemNotFound".equals(code)) throw new EwsException(code);
        }
        List<Meeting> out = new ArrayList<>();
        NodeList items = d.getElementsByTagNameNS(T, "CalendarItem");
        for (int i = 0; i < items.getLength(); i++) {
            Element it = (Element) items.item(i);
            if (isCancelled(it)) continue;
            Meeting m = new Meeting();
            m.start = Instant.parse(text(it, "Start")).toEpochMilli();
            m.end = Instant.parse(text(it, "End")).toEpochMilli();
            String sens = text(it, "Sensitivity");
            m.isPrivate = "Private".equals(sens) || "Confidential".equals(sens) || "Personal".equals(sens);
            m.subject = text(it, "Subject");
            Element org = first(it, "Organizer");
            String orgMail = org == null ? "" : text(org, "EmailAddress");
            m.organizerAddr = orgMail;
            if (org != null) {
                m.organizer = text(org, "Name");
                m.organizerInitials = initials(m.organizer, text(org, "EmailAddress"));
            }
            Map<String, String[]> people = new LinkedHashMap<>(); // e-posta -> {baş harf, yanıt}
            String roomName = "";
            for (String list : new String[]{"RequiredAttendees", "OptionalAttendees"}) {
                Element l = first(it, list);
                if (l == null) continue;
                NodeList as = l.getElementsByTagNameNS(T, "Attendee");
                for (int j = 0; j < as.getLength(); j++) {
                    Element a = (Element) as.item(j);
                    String mail = text(a, "EmailAddress");
                    String resp = text(a, "ResponseType");
                    m.rawAttendees++;
                    if (mail.equalsIgnoreCase(room)) roomName = text(a, "Name");
                    m.rawKinds.add(mail.equalsIgnoreCase(room) ? "oda" : !mail.isEmpty() && mail.equalsIgnoreCase(orgMail) ? "düzenleyen" : "diğer");
                    m.responses.merge(resp.isEmpty() ? "(boş)" : resp, 1, Integer::sum);
                    boolean isOrg = !mail.isEmpty() && mail.equalsIgnoreCase(orgMail);
                    if (mail.equalsIgnoreCase(room) || isOrg || "Organizer".equals(resp)) continue;
                    if ("PublicDL".equals(text(a, "MailboxType"))) continue;
                    String key = mail.isEmpty() ? "#" + text(a, "Name") : mail.toLowerCase(Locale.ROOT);
                    people.put(key, new String[]{fullName(text(a, "Name"), mail), resp});
                }
            }
            // Toplantı doğrudan oda takviminde açıldıysa düzenleyen odanın kendisidir: gerçek kişi bilinmez, satır gizlenir.
            if (isRoom(orgMail, m.organizer, room, roomName)) {
                if (roomName.isEmpty()) roomName = m.organizer;
                m.organizer = ""; m.organizerInitials = ""; m.organizerAddr = "";
            }
            for (Map.Entry<String, String[]> e : people.entrySet()) {
                String[] p = e.getValue();
                String mail = e.getKey().startsWith("#") ? "" : e.getKey(); // SMTP ya da Exchange iç adresi (EX)
                if ("Decline".equals(p[1])) continue;
                m.invited.add(p[0]);
                m.invitedMail.add(mail);
                if ("Accept".equals(p[1])) { m.accepted.add(p[0]); m.acceptedMail.add(mail); }
            }
            // Oda kopyasında katılımcı listesi boş gelebilir; o zaman alıcıların görünen adlarına (DisplayTo/Cc) düşülür.
            for (String field : new String[]{"DisplayTo", "DisplayCc"})
                for (String nm : text(it, field).split(";")) {
                    String n = nm.trim();
                    if (n.isEmpty()) continue;
                    m.displayNames++;
                    if (!people.isEmpty() || n.equalsIgnoreCase(roomName) || n.equalsIgnoreCase(m.organizer)) continue;
                    m.invited.add(n);
                    m.invitedMail.add("");
                }
            out.add(m);
        }
        return out;
    }

    /** Ad yoksa e-posta adından okunur ad üretir: mehmet.kaya@x -> "Mehmet Kaya". */
    static String fullName(String name, String mail) {
        if (name != null && !name.trim().isEmpty()) return name.trim();
        StringBuilder s = new StringBuilder();
        for (String w : (mail == null ? "" : mail.split("@")[0]).split("[._-]+"))
            if (!w.isEmpty()) s.append(s.length() > 0 ? " " : "").append(w.substring(0, 1).toUpperCase(Locale.forLanguageTag("tr-TR"))).append(w.substring(1));
        return s.toString();
    }

    static String initials(String name, String mail) {
        String src = name == null || name.isEmpty() ? (mail == null ? "" : mail.split("@")[0].replace('.', ' ')) : name;
        if (src.contains(",")) { String[] p = src.split(",", 2); src = p[1] + " " + p[0]; }
        StringBuilder s = new StringBuilder();
        for (String w : src.trim().split("[\\s_-]+"))
            if (!w.isEmpty() && Character.isLetter(w.charAt(0))) s.append(w.charAt(0));
        String r = s.length() > 2 ? "" + s.charAt(0) + s.charAt(s.length() - 1) : s.toString();
        return r.toUpperCase(Locale.forLanguageTag("tr-TR"));
    }

    private static void checkCodes(Document d) throws EwsException {
        NodeList f = d.getElementsByTagNameNS("http://schemas.xmlsoap.org/soap/envelope/", "Fault");
        if (f.getLength() > 0) throw new EwsException("SoapFault");
        NodeList c = d.getElementsByTagNameNS(M, "ResponseCode");
        for (int i = 0; i < c.getLength(); i++) {
            String code = c.item(i).getTextContent();
            if (!"NoError".equals(code)) throw new EwsException(code);
        }
    }

    static Document parse(String xml) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setExpandEntityReferences(false);
        try { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); } catch (Exception ignored) { }
        return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static Element first(Element e, String name) {
        NodeList n = e.getElementsByTagNameNS(T, name);
        return n.getLength() > 0 ? (Element) n.item(0) : null;
    }

    private static String text(Element e, String name) {
        Element x = first(e, name);
        return x == null ? "" : x.getTextContent().trim();
    }

    private static String f(String uri) { return "<t:FieldURI FieldURI=\"" + uri + "\"/>"; }

    static String xml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
