package com.retekey;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.util.Arrays;
import java.util.TreeSet;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** Notes and clips are in shared_prefs, which excluding "root" alone does not cover. */
public final class DataExtractionRulesTest {
    @Test
    public void everyDomainIsExcludedFromBackupAndFromTransfer() throws Exception {
        File rules = new File("src/main/res/xml/data_extraction_rules.xml");
        Element root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(rules).getDocumentElement();
        for (String way : Arrays.asList("cloud-backup", "device-transfer")) {
            NodeList excludes = ((Element) root.getElementsByTagName(way).item(0))
                .getElementsByTagName("exclude");
            TreeSet<String> domains = new TreeSet<>();
            for (int i = 0; i < excludes.getLength(); i++) {
                Element exclude = (Element) excludes.item(i);
                assertEquals(".", exclude.getAttribute("path"));
                domains.add(exclude.getAttribute("domain"));
            }
            assertEquals(way, new TreeSet<>(Arrays.asList("root", "file", "database", "sharedpref",
                "external", "device_root", "device_file", "device_database", "device_sharedpref")),
                domains);
        }
    }
}
