package tr.com.tks.odapanel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.net.InetAddress;
import java.util.Properties;
import org.junit.Test;

public class PanelServerTest {
    static Properties base() {
        Properties p = new Properties();
        p.setProperty("ews.url", "https://mail.example.com/EWS/Exchange.asmx");
        p.setProperty("ews.user", "DOM\\svc");
        p.setProperty("ews.password", "x");
        p.setProperty("room.leylak.email", "oda@example.com");
        p.setProperty("room.leylak.name", "Leylak");
        p.setProperty("allow", "*");
        return p;
    }

    @Test public void cidrAllowList() throws Exception {
        Properties p = base();
        p.setProperty("allow", "10.198.0.0/16, 127.0.0.1/32");
        PanelServer s = new PanelServer(p, new byte[0]);
        assertTrue(s.allowed(InetAddress.getByName("10.198.53.40")));
        assertTrue(s.allowed(InetAddress.getByName("127.0.0.1")));
        assertFalse(s.allowed(InetAddress.getByName("10.199.0.1")));
        assertFalse(s.allowed(InetAddress.getByName("::1"))); // IPv6 izin listesinde yoksa reddedilir
    }

    @Test public void starAllowsAllButEmptyRefused() throws Exception {
        assertTrue(new PanelServer(base(), new byte[0]).allowed(InetAddress.getByName("192.168.1.5")));
        Properties p = base(); p.remove("allow");
        try { new PanelServer(p, new byte[0]); fail(); } catch (IllegalArgumentException ok) { assertTrue(ok.getMessage().contains("allow")); }
    }

    @Test public void cidrEdges() {
        assertEquals(0L, PanelServer.cidr("0.0.0.0/0")[1]);
        assertEquals(0xFFFFFFFFL, PanelServer.cidr("1.2.3.4")[1]);
        try { PanelServer.cidr("10.0.0.0/33"); fail(); } catch (IllegalArgumentException ok) { }
        try { PanelServer.ipv4("300.1.1.1"); fail(); } catch (IllegalArgumentException ok) { }
    }

    @Test public void badConfigRejected() {
        Properties p = base(); p.remove("ews.password");
        try { new PanelServer(p, new byte[0]); fail(); } catch (IllegalArgumentException ok) { assertTrue(ok.getMessage().contains("ews.password")); }
        Properties q = base(); q.setProperty("room.Kötü/Oda.email", "a@b");
        try { new PanelServer(q, new byte[0]); fail(); } catch (IllegalArgumentException ok) { }
        Properties r = base(); r.remove("room.leylak.email");
        try { new PanelServer(r, new byte[0]); fail(); } catch (IllegalArgumentException ok) { }
    }
}
