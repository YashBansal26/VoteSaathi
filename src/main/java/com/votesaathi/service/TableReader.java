package com.votesaathi.service;

import org.springframework.http.HttpStatus;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads the first sheet of an Excel workbook (.xlsx) or a CSV file into rows of text, with no extra libraries.
 * Excel dates (stored as day numbers) are turned into yyyy-mm-dd. XML is parsed with external entities switched off.
 */
public final class TableReader {
    private TableReader() {}
    static final int MAX_ROWS = 5000;
    private static final long MAX_PART = 30L * 1024 * 1024;

    public static List<List<String>> read(String filename, byte[] data) {
        String f = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        boolean zip = data.length > 4 && data[0] == 'P' && data[1] == 'K';
        if (f.endsWith(".xls") && !zip) throw new ApiException(HttpStatus.BAD_REQUEST, "Save the sheet as .xlsx (Excel 2007 or later) or .csv and try again.");
        List<List<String>> rows = zip ? xlsx(data) : csv(new String(stripBom(data), StandardCharsets.UTF_8));
        rows.removeIf(r -> r.stream().allMatch(c -> c == null || c.isBlank()));
        if (rows.size() > MAX_ROWS + 1) throw new ApiException(HttpStatus.BAD_REQUEST, "The file has more than " + MAX_ROWS + " rows. Split it into smaller files.");
        return rows;
    }

    private static byte[] stripBom(byte[] d) {
        return d.length >= 3 && (d[0] & 0xff) == 0xEF && (d[1] & 0xff) == 0xBB && (d[2] & 0xff) == 0xBF ? Arrays.copyOfRange(d, 3, d.length) : d;
    }

    /** RFC 4180 CSV: quoted fields, doubled quotes, commas and line breaks inside quotes. Semicolons work too. */
    static List<List<String>> csv(String text) {
        char sep = text.lines().findFirst().map(l -> l.chars().filter(c -> c == ';').count() > l.chars().filter(c -> c == ',').count() ? ';' : ',').orElse(',');
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (q) {
                if (c == '"') { if (i + 1 < text.length() && text.charAt(i + 1) == '"') { cell.append('"'); i++; } else q = false; }
                else cell.append(c);
            } else if (c == '"') q = true;
            else if (c == sep) { row.add(cell.toString().trim()); cell.setLength(0); }
            else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString().trim()); cell.setLength(0); rows.add(row); row = new ArrayList<>();
                if (rows.size() > MAX_ROWS + 1) return rows;
            } else cell.append(c);
        }
        if (cell.length() > 0 || !row.isEmpty()) { row.add(cell.toString().trim()); rows.add(row); }
        return rows;
    }

    static List<List<String>> xlsx(byte[] data) {
        Map<String, byte[]> parts = new HashMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry e;
            long total = 0;
            while ((e = z.getNextEntry()) != null) {
                String n = e.getName();
                if (!(n.equals("xl/sharedStrings.xml") || n.equals("xl/workbook.xml") || n.equals("xl/_rels/workbook.xml.rels")
                    || n.equals("xl/styles.xml") || n.startsWith("xl/worksheets/sheet"))) continue;
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int r;
                while ((r = z.read(buf)) > 0) {
                    out.write(buf, 0, r);
                    total += r;
                    if (total > MAX_PART) throw new ApiException(HttpStatus.BAD_REQUEST, "The workbook is too large.");
                }
                parts.put(n, out.toByteArray());
            }
        } catch (ApiException x) {
            throw x;
        } catch (Exception x) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This file could not be read as an Excel workbook.");
        }
        try {
            List<String> shared = new ArrayList<>();
            if (parts.containsKey("xl/sharedStrings.xml")) {
                NodeList sis = parse(parts.get("xl/sharedStrings.xml")).getElementsByTagNameNS("*", "si");
                for (int i = 0; i < sis.getLength(); i++) {
                    StringBuilder sb = new StringBuilder();
                    NodeList ts = ((Element) sis.item(i)).getElementsByTagNameNS("*", "t");
                    for (int j = 0; j < ts.getLength(); j++) sb.append(ts.item(j).getTextContent());
                    shared.add(sb.toString());
                }
            }
            Set<Integer> dateStyles = dateStyles(parts.get("xl/styles.xml"));
            byte[] sheet = parts.get(firstSheet(parts));
            if (sheet == null) throw new ApiException(HttpStatus.BAD_REQUEST, "The workbook has no sheets.");
            List<List<String>> rows = new ArrayList<>();
            NodeList rs = parse(sheet).getElementsByTagNameNS("*", "row");
            for (int i = 0; i < rs.getLength() && rows.size() <= MAX_ROWS + 1; i++) {
                List<String> row = new ArrayList<>();
                NodeList cs = ((Element) rs.item(i)).getElementsByTagNameNS("*", "c");
                for (int j = 0; j < cs.getLength(); j++) {
                    Element c = (Element) cs.item(j);
                    int col = column(c.getAttribute("r"), row.size());
                    while (row.size() < col) row.add("");
                    row.add(value(c, shared, dateStyles).trim());
                }
                rows.add(row);
            }
            return rows;
        } catch (ApiException x) {
            throw x;
        } catch (Exception x) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This file could not be read as an Excel workbook.");
        }
    }

    private static String firstSheet(Map<String, byte[]> parts) throws Exception {
        if (parts.containsKey("xl/workbook.xml") && parts.containsKey("xl/_rels/workbook.xml.rels")) {
            NodeList sheets = parse(parts.get("xl/workbook.xml")).getElementsByTagNameNS("*", "sheet");
            if (sheets.getLength() > 0) {
                String rid = ((Element) sheets.item(0)).getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
                NodeList rels = parse(parts.get("xl/_rels/workbook.xml.rels")).getElementsByTagNameNS("*", "Relationship");
                for (int i = 0; i < rels.getLength(); i++) {
                    Element r = (Element) rels.item(i);
                    if (r.getAttribute("Id").equals(rid)) {
                        String t = r.getAttribute("Target");
                        return t.startsWith("/") ? t.substring(1) : "xl/" + t;
                    }
                }
            }
        }
        return parts.keySet().stream().filter(k -> k.startsWith("xl/worksheets/sheet")).sorted().findFirst().orElse("");
    }

    /** Style indexes whose number format is a date, so their numbers can be shown as dates. */
    private static Set<Integer> dateStyles(byte[] styles) throws Exception {
        Set<Integer> out = new HashSet<>();
        if (styles == null) return out;
        Document d = parse(styles);
        Set<Integer> customDate = new HashSet<>();
        NodeList fmts = d.getElementsByTagNameNS("*", "numFmt");
        for (int i = 0; i < fmts.getLength(); i++) {
            Element f = (Element) fmts.item(i);
            String code = f.getAttribute("formatCode").toLowerCase(Locale.ROOT).replaceAll("\\[[^]]*]|\"[^\"]*\"", "");
            if (code.contains("d") && code.contains("m") || code.contains("y")) customDate.add(Integer.parseInt(f.getAttribute("numFmtId")));
        }
        NodeList xfs = d.getElementsByTagNameNS("*", "cellXfs");
        if (xfs.getLength() == 0) return out;
        NodeList xf = ((Element) xfs.item(0)).getElementsByTagNameNS("*", "xf");
        for (int i = 0; i < xf.getLength(); i++) {
            String a = ((Element) xf.item(i)).getAttribute("numFmtId");
            int id = a.isEmpty() ? 0 : Integer.parseInt(a);
            if ((id >= 14 && id <= 17) || id == 22 || (id >= 27 && id <= 36) || (id >= 50 && id <= 58) || customDate.contains(id)) out.add(i);
        }
        return out;
    }

    private static String value(Element c, List<String> shared, Set<Integer> dateStyles) {
        String t = c.getAttribute("t");
        NodeList vs = c.getElementsByTagNameNS("*", "v");
        String v = vs.getLength() > 0 ? vs.item(0).getTextContent() : "";
        switch (t) {
            case "s": return v.isEmpty() ? "" : shared.get(Integer.parseInt(v));
            case "inlineStr": {
                StringBuilder sb = new StringBuilder();
                NodeList ts = c.getElementsByTagNameNS("*", "t");
                for (int i = 0; i < ts.getLength(); i++) sb.append(ts.item(i).getTextContent());
                return sb.toString();
            }
            case "b": return "1".equals(v) ? "TRUE" : "FALSE";
            case "str", "e": return v;
            default: {
                if (v.isEmpty()) return "";
                String st = c.getAttribute("s");
                double n = Double.parseDouble(v);
                if (!st.isEmpty() && dateStyles.contains(Integer.parseInt(st)) && n > 0 && n < 2958466)
                    return LocalDate.of(1899, 12, 30).plusDays((long) Math.floor(n)).toString();
                if (n == Math.rint(n) && Math.abs(n) < 1e15) return String.valueOf((long) n);
                return v;
            }
        }
    }

    private static int column(String ref, int fallback) {
        if (ref == null || ref.isEmpty()) return fallback;
        int col = 0, i = 0;
        while (i < ref.length() && Character.isLetter(ref.charAt(i))) col = col * 26 + (Character.toUpperCase(ref.charAt(i++)) - 'A' + 1);
        return col == 0 ? fallback : col - 1;
    }

    private static Document parse(byte[] xml) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.setFeature("http://xml.org/sax/features/external-general-entities", false);
        f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        f.setXIncludeAware(false);
        f.setExpandEntityReferences(false);
        DocumentBuilder b = f.newDocumentBuilder();
        try (InputStream in = new ByteArrayInputStream(xml)) { return b.parse(in); }
    }
}
