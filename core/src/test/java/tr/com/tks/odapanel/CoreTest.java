package tr.com.tks.odapanel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class CoreTest {
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
    static byte[] unhex(String h) { byte[] b = new byte[h.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16); return b; }

    @Test public void md4Rfc1320() {
        assertEquals("31d6cfe0d16ae931b73c59d7e0c089c0", hex(Md4.digest(new byte[0])));
        assertEquals("a448017aaf21d8525fc10ae87aa6729d", hex(Md4.digest("abc".getBytes(StandardCharsets.US_ASCII))));
        assertEquals("e33b4ddc9c38f2199c3e7b164fcc0536", hex(Md4.digest("12345678901234567890123456789012345678901234567890123456789012345678901234567890".getBytes(StandardCharsets.US_ASCII))));
    }

    @Test public void ntHashAndNtowfv2_msNlmp() throws Exception {
        assertEquals("a4f49c406510bdcab6824ee7c30fd852", hex(Md4.digest(Ntlm.utf16("Password"))));
        assertEquals("0c868a403bfd7a93a3001ef22ef02e3f", hex(Ntlm.ntowfv2("Password", "User", "Domain")));
    }

    @Test public void ntProof_msNlmp424() throws Exception {
        java.io.ByteArrayOutputStream av = new java.io.ByteArrayOutputStream();
        byte[] d = Ntlm.utf16("Domain"), s = Ntlm.utf16("Server");
        av.write(new byte[]{2, 0, (byte) d.length, 0}); av.write(d);
        av.write(new byte[]{1, 0, (byte) s.length, 0}); av.write(s);
        av.write(new byte[]{0, 0, 0, 0});
        byte[] temp = Ntlm.temp(new byte[8], unhex("aaaaaaaaaaaaaaaa"), av.toByteArray());
        byte[] ntowf = Ntlm.ntowfv2("Password", "User", "Domain");
        byte[] proof = Ntlm.ntProof(ntowf, unhex("0123456789abcdef"), temp);
        assertEquals("68cd0ab851e51c96aabc927bebef6a1c", hex(proof));
        assertEquals("8de40ccadbc14a82f15cb0ad0de95ca3", hex(Ntlm.hmacMd5(ntowf, proof)));
    }

    @Test public void type3Structure() throws Exception {
        Ntlm n = new Ntlm("DOM\\svc-panel", "x");
        byte[] t1 = n.type1();
        assertEquals(32, t1.length);
        // sahte Type2: targetInfo = NbDomain "TKS" + EOL
        byte[] dom = Ntlm.utf16("TKS");
        byte[] ti = new byte[4 + dom.length + 4];
        ti[0] = 2; ti[2] = (byte) dom.length; System.arraycopy(dom, 0, ti, 4, dom.length);
        java.nio.ByteBuffer b = Ntlm.le(48 + ti.length);
        b.put("NTLMSSP\0".getBytes(StandardCharsets.US_ASCII)).putInt(2).putLong(0).putInt(Ntlm.FLAGS)
                .put(unhex("0123456789abcdef")).putLong(0).putShort((short) ti.length).putShort((short) ti.length).putInt(48).put(ti);
        byte[] t3 = n.type3(b.array(), new byte[16], "HTTP/mail.example.com");
        assertEquals(3, Ntlm.u32(t3, 8));
        int ntLen = Ntlm.u16(t3, 20), ntOff = Ntlm.u32(t3, 24);
        assertTrue(ntOff + ntLen <= t3.length);
        int userLen = Ntlm.u16(t3, 36), userOff = Ntlm.u32(t3, 40);
        assertEquals("svc-panel", new String(t3, userOff, userLen, StandardCharsets.UTF_16LE));
        boolean micSet = false; for (int i = 72; i < 88; i++) micSet |= t3[i] != 0;
        assertTrue(micSet);
    }

    @Test public void badType2Rejected() throws Exception {
        try { new Ntlm("a", "b").type3(new byte[10], null, null); fail(); } catch (IllegalArgumentException ok) { }
    }

    static final String S = "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" xmlns:m=\"" + Ews.M + "\" xmlns:t=\"" + Ews.T + "\"><s:Body>";

    @Test public void parseFind() throws Exception {
        String x = S + "<m:FindItemResponse><m:ResponseMessages><m:FindItemResponseMessage ResponseClass=\"Success\"><m:ResponseCode>NoError</m:ResponseCode>"
                + "<m:RootFolder><t:Items><t:CalendarItem><t:ItemId Id=\"A1\" ChangeKey=\"c\"/></t:CalendarItem><t:CalendarItem><t:ItemId Id=\"B2\"/></t:CalendarItem></t:Items></m:RootFolder>"
                + "</m:FindItemResponseMessage></m:ResponseMessages></m:FindItemResponse></s:Body></s:Envelope>";
        assertEquals(List.of("A1", "B2"), Ews.parseFindItem(x));
    }

    @Test public void findErrorCodeThrows() throws Exception {
        String x = S + "<m:FindItemResponse><m:ResponseMessages><m:FindItemResponseMessage ResponseClass=\"Error\"><m:ResponseCode>ErrorNonExistentMailbox</m:ResponseCode>"
                + "</m:FindItemResponseMessage></m:ResponseMessages></m:FindItemResponse></s:Body></s:Envelope>";
        try { Ews.parseFindItem(x); fail(); } catch (Ews.EwsException e) { assertEquals("ErrorNonExistentMailbox", e.code); }
    }

    static String att(String name, String mail, String resp) {
        return "<t:Attendee><t:Mailbox><t:Name>" + name + "</t:Name><t:EmailAddress>" + mail + "</t:EmailAddress></t:Mailbox><t:ResponseType>" + resp + "</t:ResponseType></t:Attendee>";
    }

    @Test public void roomAsOrganizerHidden() throws Exception {
        String x = S + "<m:GetItemResponse><m:ResponseMessages><m:GetItemResponseMessage><m:Items>"
                + "<t:CalendarItem><t:Subject>A</t:Subject><t:Start>2026-11-25T07:30:00Z</t:Start><t:End>2026-11-25T08:30:00Z</t:End>"
                + "<t:Organizer><t:Mailbox><t:Name>Örnek Oda</t:Name><t:EmailAddress>oda@x</t:EmailAddress></t:Mailbox></t:Organizer>"
                + "<t:RequiredAttendees>" + att("Ali Veli Yılmaz", "a@x", "Accept") + "</t:RequiredAttendees></t:CalendarItem>"
                + "<t:CalendarItem><t:Subject>B</t:Subject><t:Start>2026-11-25T09:00:00Z</t:Start><t:End>2026-11-25T10:00:00Z</t:End>"
                + "<t:Organizer><t:Mailbox><t:Name>Örnek Oda</t:Name><t:EmailAddress>/o=Org/ou=Grup/cn=Recipients/cn=0123456789abcdef0123456789abcdef-oda</t:EmailAddress></t:Mailbox></t:Organizer>"
                + "<t:DisplayTo>Örnek Oda</t:DisplayTo></t:CalendarItem>"
                + "<t:CalendarItem><t:Subject>C</t:Subject><t:Start>2026-11-25T11:00:00Z</t:Start><t:End>2026-11-25T12:00:00Z</t:End>"
                + "<t:Organizer><t:Mailbox><t:Name>Ayşe Kara</t:Name><t:EmailAddress>/o=Org/ou=Grup/cn=Recipients/cn=0123456789abcdef0123456789abcdef-x-oda</t:EmailAddress></t:Mailbox></t:Organizer></t:CalendarItem>"
                + "</m:Items></m:GetItemResponseMessage></m:ResponseMessages></m:GetItemResponse></s:Body></s:Envelope>";
        List<Ews.Meeting> ms = Ews.parseGetItem(x, "oda@x");
        assertEquals("", ms.get(0).organizer);
        assertEquals("", ms.get(0).organizerAddr);
        assertEquals(List.of("Ali Veli Yılmaz"), ms.get(0).accepted);
        assertEquals("", ms.get(1).organizer);
        assertTrue(ms.get(1).invited.isEmpty()); // oda kendi davetlisi olarak da görünmez
        assertEquals("Ayşe Kara", ms.get(2).organizer); // takma adı "x-oda": oda sanılmamalı
        assertTrue(!Ews.isRoom("", "Ali", "", ""));    // oda adresi boşken kimse gizlenmez
    }

    @Test public void parseGetItem() throws Exception {
        String x = S + "<m:GetItemResponse><m:ResponseMessages><m:GetItemResponseMessage><m:Items>"
                + "<t:CalendarItem><t:Subject>Bütçe &amp; plan</t:Subject><t:Sensitivity>Normal</t:Sensitivity><t:Start>2026-11-25T07:30:00Z</t:Start><t:End>2026-11-25T08:30:00Z</t:End>"
                + "<t:IsCancelled>false</t:IsCancelled><t:Organizer><t:Mailbox><t:Name>Elif Demir</t:Name><t:EmailAddress>e@x</t:EmailAddress></t:Mailbox></t:Organizer>"
                + "<t:RequiredAttendees>" + att("Elif Demir", "e@x", "Organizer") + att("Hasan Çelik", "h@x", "Accept") + att("Hüseyin Çakır", "hc@x", "Accept") + att("İsmail Şahin", "i@x", "Accept") + att("Örnek Oda", "oda@x", "Accept") + att("Zeki Tan", "z@x", "Decline") + "</t:RequiredAttendees>"
                + "<t:OptionalAttendees>" + att("Gül Uz", "g@x", "Tentative") + "</t:OptionalAttendees></t:CalendarItem>"
                + "<t:CalendarItem><t:Subject>Gizli</t:Subject><t:Sensitivity>Private</t:Sensitivity><t:Start>2026-11-25T10:00:00Z</t:Start><t:End>2026-11-25T11:00:00Z</t:End></t:CalendarItem>"
                + "<t:CalendarItem><t:Subject>İptal</t:Subject><t:Start>2026-11-25T12:00:00Z</t:Start><t:End>2026-11-25T13:00:00Z</t:End><t:IsCancelled>true</t:IsCancelled></t:CalendarItem>"
                + "</m:Items></m:GetItemResponseMessage></m:ResponseMessages></m:GetItemResponse></s:Body></s:Envelope>";
        List<Ews.Meeting> ms = Ews.parseGetItem(x, "ODA@x");
        assertEquals(2, ms.size());
        Ews.Meeting m = ms.get(0);
        assertEquals("Bütçe & plan", m.subject);
        assertEquals("ED", m.organizerInitials);
        assertEquals(List.of("Hasan Çelik", "Hüseyin Çakır", "İsmail Şahin"), m.accepted);
        assertEquals(4, m.invited.size()); // organizatör ve reddeden hariç, aynı baş harfler birleşmez
        assertTrue(ms.get(1).isPrivate);
    }

    @Test public void fullNameFallback() {
        assertEquals("Elif Demir", Ews.fullName(" Elif Demir ", "x@y"));
        assertEquals("Mehmet Kaya", Ews.fullName("", "mehmet.kaya@x"));
        assertEquals("İsmail Can", Ews.fullName(null, "ismail_can@x"));
    }

    @Test public void initials() {
        assertEquals("ED", Ews.initials("Elif Demir", ""));
        assertEquals("İK", Ews.initials("ismail kaya", ""));
        assertEquals("EB", Ews.initials("Bilgin, Emre", ""));
        assertEquals("AT", Ews.initials("Ali Veli Tan", ""));
        assertEquals("MK", Ews.initials("", "mehmet.kaya@x"));
    }

    @Test public void jsonEscapesAndFallback() {
        Ews.Meeting m = new Ews.Meeting();
        m.subject = "a\"b</script>"; m.invited.add("ZT");
        List<Ews.Meeting> l = new ArrayList<>(); l.add(m);
        String j = PanelJson.build("Oda", "5. Kat", l, false, "Bağlantı yok", "2026-11-25", 0);
        assertTrue(j.contains("\"kind\":\"invited\""));
        assertTrue(j.contains("a\\\"b\\u003c/script>"));
        assertTrue(j.contains("\"ok\":false"));
    }

    static String getResp(String code, String items) {
        return S + "<m:GetItemResponse><m:ResponseMessages><m:GetItemResponseMessage><m:ResponseCode>" + code + "</m:ResponseCode><m:Items>"
                + items + "</m:Items></m:GetItemResponseMessage></m:ResponseMessages></m:GetItemResponse></s:Body></s:Envelope>";
    }

    @Test public void getItemErrorFailsWholeRefresh() throws Exception {
        try { Ews.parseGetItem(getResp("ErrorAccessDenied", ""), "r@x"); fail(); } catch (Ews.EwsException e) { assertEquals("ErrorAccessDenied", e.code); }
        String fault = "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"><s:Body><s:Fault><faultcode>a</faultcode></s:Fault></s:Body></s:Envelope>";
        try { Ews.parseGetItem(fault, "r@x"); fail(); } catch (Ews.EwsException e) { assertEquals("SoapFault", e.code); }
    }

    @Test public void deletedItemTolerated() throws Exception {
        String ok = "<t:CalendarItem><t:Subject>A</t:Subject><t:Start>2026-11-25T07:00:00Z</t:Start><t:End>2026-11-25T08:00:00Z</t:End></t:CalendarItem>";
        String x = S + "<m:GetItemResponse><m:ResponseMessages>"
                + "<m:GetItemResponseMessage><m:ResponseCode>NoError</m:ResponseCode><m:Items>" + ok + "</m:Items></m:GetItemResponseMessage>"
                + "<m:GetItemResponseMessage><m:ResponseCode>ErrorItemNotFound</m:ResponseCode><m:Items/></m:GetItemResponseMessage>"
                + "</m:ResponseMessages></m:GetItemResponse></s:Body></s:Envelope>";
        assertEquals(1, Ews.parseGetItem(x, "r@x").size());
    }

    @Test public void privateMaskedBeforeLeavingJava() {
        Ews.Meeting m = new Ews.Meeting();
        m.subject = "Gizli konu"; m.organizerInitials = "ED"; m.isPrivate = true; m.accepted.add("HÇ");
        List<Ews.Meeting> l = new ArrayList<>(); l.add(m);
        String j = PanelJson.build("L", "", l, true, "", "2026-11-25", 1);
        assertTrue(!j.contains("Gizli") && !j.contains("ED") && !j.contains("HÇ"));
        assertTrue(j.contains("\"day\":\"2026-11-25\""));
    }

    @Test public void badType2OffsetsRejected() throws Exception {
        java.nio.ByteBuffer b = Ntlm.le(48);
        b.put("NTLMSSP\0".getBytes(StandardCharsets.US_ASCII)).putInt(2).putLong(0).putInt(Ntlm.FLAGS).putLong(0).putLong(0).putShort((short) 500).putShort((short) 500).putInt(48);
        Ntlm n = new Ntlm("a", "b"); n.type1();
        try { n.type3(b.array(), null, null); fail(); } catch (IllegalArgumentException ok) { }
    }

    @Test public void emptyEmailsNotTreatedAsOrganizer() throws Exception {
        String x = S + "<m:GetItemResponse><m:ResponseMessages><m:GetItemResponseMessage><m:ResponseCode>NoError</m:ResponseCode><m:Items>"
                + "<t:CalendarItem><t:Start>2026-11-25T07:00:00Z</t:Start><t:End>2026-11-25T08:00:00Z</t:End>"
                + "<t:Organizer><t:Mailbox><t:Name>Levent Ok</t:Name></t:Mailbox></t:Organizer>"
                + "<t:RequiredAttendees>" + att("Ayşe Yıldız", "", "Unknown") + att("Mert Kurt", "", "Unknown") + "</t:RequiredAttendees>"
                + "</t:CalendarItem></m:Items></m:GetItemResponseMessage></m:ResponseMessages></m:GetItemResponse></s:Body></s:Envelope>";
        Ews.Meeting m = Ews.parseGetItem(x, "r@x").get(0);
        assertEquals(List.of("Ayşe Yıldız", "Mert Kurt"), m.invited);
        assertEquals(2, m.rawAttendees);
        assertEquals(Integer.valueOf(2), m.responses.get("Unknown"));
    }

    @Test public void displayToFallbackWhenAttendeesMissing() throws Exception {
        String x = S + "<m:GetItemResponse><m:ResponseMessages><m:GetItemResponseMessage><m:ResponseCode>NoError</m:ResponseCode><m:Items>"
                + "<t:CalendarItem><t:DisplayTo>Örnek Oda; Ali Veli Yılmaz; Ayşe Kara</t:DisplayTo>"
                + "<t:Start>2026-11-25T06:30:00Z</t:Start><t:End>2026-11-25T07:00:00Z</t:End>"
                + "<t:Organizer><t:Mailbox><t:Name>Örnek Düzenleyen</t:Name><t:EmailAddress>e@x</t:EmailAddress></t:Mailbox></t:Organizer>"
                + "<t:RequiredAttendees>" + att("Örnek Oda", "oda@x", "Unknown") + "</t:RequiredAttendees>"
                + "</t:CalendarItem></m:Items></m:GetItemResponseMessage></m:ResponseMessages></m:GetItemResponse></s:Body></s:Envelope>";
        Ews.Meeting m = Ews.parseGetItem(x, "oda@x").get(0);
        assertEquals(List.of("Ali Veli Yılmaz", "Ayşe Kara"), m.invited);
        assertEquals(3, m.displayNames);
        assertEquals(List.of("oda"), m.rawKinds);
    }

    @Test public void departmentOnlyOnSingleMatch() throws Exception {
        String one = S + "<m:ResolveNamesResponse><m:ResponseMessages><m:ResolveNamesResponseMessage ResponseClass=\"Success\"><m:ResponseCode>NoError</m:ResponseCode>"
                + "<m:ResolutionSet><t:Resolution><t:Mailbox><t:Name>Ayşe Kara</t:Name></t:Mailbox><t:Contact><t:Department>Bilgi Teknolojileri</t:Department></t:Contact></t:Resolution></m:ResolutionSet>"
                + "</m:ResolveNamesResponseMessage></m:ResponseMessages></m:ResolveNamesResponse></s:Body></s:Envelope>";
        one = one.replace("<t:Name>Ayşe Kara</t:Name>", "<t:Name>Ayşe Kara</t:Name><t:EmailAddress>H.Gorur@x</t:EmailAddress>");
        assertEquals("Bilgi Teknolojileri", Ews.parseDepartment(one, "h.gorur@x"));
        assertEquals("", Ews.parseDepartment(one, "h.gor@x")); // kısmi eşleşme başka kişi: departman yazılmaz
        String two = one.replace("</t:Resolution></m:ResolutionSet>", "</t:Resolution><t:Resolution><t:Contact><t:Department>Hasar</t:Department></t:Contact></t:Resolution></m:ResolutionSet>");
        assertEquals("", Ews.parseDepartment(two, "h.gorur@x"));
        assertTrue(Ews.resolveNames("a&b@x").contains("smtp:a&amp;b@x"));
    }

    @Test public void departmentsInJsonButNotForPrivate() {
        Ews.Meeting m = new Ews.Meeting();
        m.invited.add("Ahmet Yılmaz"); m.invitedMail.add("a1@x"); m.invited.add("Ahmet Yılmaz"); m.invitedMail.add("a2@x");
        Ews.Meeting p = new Ews.Meeting(); p.isPrivate = true; p.invited.add("Gizli Kişi"); p.invitedMail.add("g@x");
        java.util.Map<String, String> dep = java.util.Map.of("a1@x", "BT", "a2@x", "Hasar", "g@x", "İK");
        String j = PanelJson.build("L", "", List.of(m, p), true, "", "2026-11-25", 1, mail -> dep.getOrDefault(mail, ""));
        assertTrue(j.contains("\"dk\":[\"BT\",\"Hasar\"]")); // aynı adlı iki kişi ayrı departman
        assertTrue(!j.contains("Gizli Kişi") && !j.contains("İK"));
    }

    @Test public void cancelledByStateButFreeStaysVisible() throws Exception {
        String base = "<t:Start>2026-11-25T07:00:00Z</t:Start><t:End>2026-11-25T08:00:00Z</t:End>";
        String x = getResp("NoError", "<t:CalendarItem><t:Subject>A</t:Subject>" + base + "<t:AppointmentState>7</t:AppointmentState></t:CalendarItem>"
                + "<t:CalendarItem><t:Subject>B</t:Subject>" + base + "<t:LegacyFreeBusyStatus>Free</t:LegacyFreeBusyStatus></t:CalendarItem>"
                + "<t:CalendarItem><t:Subject>C</t:Subject>" + base + "<t:AppointmentState>3</t:AppointmentState><t:LegacyFreeBusyStatus>Busy</t:LegacyFreeBusyStatus></t:CalendarItem>");
        List<Ews.Meeting> ms = Ews.parseGetItem(x, "r@x");
        assertEquals(2, ms.size()); // A iptal (bit 4) gizlenir; B "boş" görünse de gerçek toplantı, gösterilir
        assertEquals("B", ms.get(0).subject);
    }

    @Test public void exchangeInternalAddressLookup() throws Exception {
        String dn = "/o=TKS/ou=Exchange Administrative Group/cn=Recipients/cn=ebilkil";
        assertTrue(Ews.resolveNames(dn).contains(">" + dn + "<"));
        String one = S + "<m:ResolveNamesResponse><m:ResponseMessages><m:ResolveNamesResponseMessage><m:ResponseCode>NoError</m:ResponseCode>"
                + "<m:ResolutionSet><t:Resolution><t:Mailbox><t:EmailAddress>erdinc.bilkil@x</t:EmailAddress></t:Mailbox>"
                + "<t:Contact><t:Department>BT</t:Department><t:JobTitle>Sistem Yöneticisi</t:JobTitle></t:Contact></t:Resolution></m:ResolutionSet>"
                + "</m:ResolveNamesResponseMessage></m:ResponseMessages></m:ResolveNamesResponse></s:Body></s:Envelope>";
        String[] r = Ews.parseContact(one, dn);
        assertEquals("BT", r[0]); assertEquals("", r[1]); // unvan okunmaz
    }

    @Test public void organizerDeptInJsonNoTitle() {
        Ews.Meeting m = new Ews.Meeting(); m.organizer = "Örnek Düzenleyen"; m.organizerAddr = "e@x";
        String j = PanelJson.build("L", "", List.of(m), true, "", "d", 1, a -> "e@x".equals(a) ? "BT" : "");
        assertTrue(j.contains("\"od\":\"BT\"") && !j.contains("\"ot\""));
    }

    @Test public void updaterParsesLatestRelease() {
        String j = "{\"tag_name\":\"v1.0.21\",\"assets\":[{\"name\":\"oda-panel.apk\",\"browser_download_url\":\"https://github.com/bilkil53/exc-toplant--oda-panel/releases/download/v1.0.21/oda-panel.apk\"}]}";
        Updater.Release r = Updater.parse(j);
        assertEquals(21L, r.code);
        assertEquals("1.0.21", r.name);
        assertTrue(Updater.isNewer(r, 18) && !Updater.isNewer(r, 21) && !Updater.isNewer(r, 30));
        // başka depodan ya da başka addan dosya kabul edilmez
        assertTrue(Updater.parse(j.replace("bilkil53/exc-toplant--oda-panel/releases", "kotu/depo/releases")) == null);
        assertTrue(Updater.parse(j.replace("download/v1.0.21/oda-panel.apk", "download/v1.0.21/baska.apk")) == null);
        assertTrue(Updater.parse("{}") == null && Updater.parse(null) == null);
    }
}
