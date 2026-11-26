package app.timestables;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import app.timestables.core.Badges;

import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.TreeSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Every language has everything: each string of res/values (English) in each values-xx with the same
 * placeholders, a name and description for every badge, and a riddle bank of its own.
 */
public class LanguagesTest {
    private static final File RES = new File("src/main/res");
    private static final File ASSETS = new File("src/main/assets");
    private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z]");

    /** values-xx folders that hold a strings.xml. */
    private static List<File> translations() {
        List<File> out = new ArrayList<>();
        File[] dirs = RES.listFiles((d, name) -> name.startsWith("values-") && new File(d, name + "/strings.xml").isFile());
        if (dirs != null) Collections.addAll(out, dirs);
        return out;
    }

    /** Name -> the placeholders of each text (all items of a plural or array, in order). */
    private static Map<String, List<String>> read(File strings) throws Exception {
        Element root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(strings).getDocumentElement();
        Map<String, List<String>> out = new TreeMap<>();
        NodeList nodes = root.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node n = nodes.item(i);
            if (!(n instanceof Element)) continue;
            Element e = (Element) n;
            String name = e.getTagName() + " " + e.getAttribute("name");
            List<String> texts = new ArrayList<>();
            if (e.getTagName().equals("string")) {
                texts.add(e.getTextContent());
            } else {
                NodeList items = e.getElementsByTagName("item");
                for (int j = 0; j < items.getLength(); j++) texts.add(items.item(j).getTextContent());
            }
            List<String> placeholders = new ArrayList<>();
            for (String t : texts) {
                assertTrue(strings + ": " + name + " is empty", !t.trim().isEmpty());
                Matcher m = PLACEHOLDER.matcher(t.replace("%%", ""));
                Set<String> found = new TreeSet<>();
                while (m.find()) found.add(m.group());
                placeholders.add(String.join(" ", found));
            }
            out.put(name, placeholders);
        }
        return out;
    }

    @Test
    public void thereIsAtLeastOneTranslation() {
        assertTrue(translations().size() >= 1);
    }

    @Test
    public void everyLanguageHasEveryStringWithTheSamePlaceholders() throws Exception {
        Map<String, List<String>> english = read(new File(RES, "values/strings.xml"));
        for (File dir : translations()) {
            Map<String, List<String>> other = read(new File(dir, "strings.xml"));
            for (Map.Entry<String, List<String>> e : english.entrySet()) {
                if (e.getKey().startsWith("string-array")) {
                    assertTrue(dir.getName() + " lacks " + e.getKey(), other.containsKey(e.getKey()));
                    continue; // as many phrases as the language likes
                }
                if (e.getKey().startsWith("plurals")) {
                    assertTrue(dir.getName() + " lacks " + e.getKey(), other.containsKey(e.getKey()));
                    continue; // each language has its own plural forms
                }
                assertEquals(dir.getName() + ": placeholders of " + e.getKey(), e.getValue(), other.get(e.getKey()));
            }
            for (String name : other.keySet()) {
                if (!english.containsKey(name)) fail(dir.getName() + " has " + name + ", which English doesn't");
            }
        }
    }

    @Test
    public void everyBadgeHasANameAndDescriptionInEveryLanguage() throws Exception {
        List<File> files = new ArrayList<>();
        files.add(new File(RES, "values/strings.xml"));
        for (File dir : translations()) files.add(new File(dir, "strings.xml"));
        for (File f : files) {
            Map<String, List<String>> strings = read(f);
            for (Badges.Badge b : Badges.FIXED) {
                assertTrue(f + " lacks badge_" + b.id, strings.containsKey("string badge_" + b.id));
                assertTrue(f + " lacks badge_" + b.id + "_desc", strings.containsKey("string badge_" + b.id + "_desc"));
            }
        }
    }

    /** Riddles are written for each language (RiddleTest checks each bank parses). */
    @Test
    public void everyLanguageHasARiddleBankOfItsOwn() {
        for (String lang : Lang.SUPPORTED) {
            File file = new File(ASSETS, lang + "/riddles.txt");
            assertTrue(file + " is missing", file.isFile());
        }
    }

    /** The string "lang" names the assets folder: it must match the values folder it is in. */
    @Test
    public void everyLanguageCodeMatchesItsFolder() throws Exception {
        assertEquals(Lang.SUPPORTED.size(), Lang.NAMES.size());
        for (String lang : Lang.SUPPORTED) {
            File f = new File(RES, (lang.equals("en") ? "values" : "values-" + lang) + "/strings.xml");
            assertTrue(f + " is missing", f.isFile());
            Element root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f).getDocumentElement();
            NodeList strings = root.getElementsByTagName("string");
            String code = null;
            for (int i = 0; i < strings.getLength(); i++) {
                Element e = (Element) strings.item(i);
                if (e.getAttribute("name").equals("lang")) code = e.getTextContent();
            }
            assertEquals(f + ": string lang", lang, code);
        }
    }
}
