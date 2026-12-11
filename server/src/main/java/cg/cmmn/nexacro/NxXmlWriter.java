package cg.cmmn.nexacro;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Map;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

/**
 * <pre>
 * @title   넥사크로 Dataset XML 생성기
 * @desc    응답(Parameters + Dataset)을 넥사크로 XML 포맷으로 쓴다.
 * </pre>
 *
 * 타입 매핑 (DB → 넥사크로)
 * <ul>
 *   <li>Number(Oracle NUMBER → BigDecimal) → BIGDECIMAL</li>
 *   <li>java.util.Date / Timestamp / LocalDateTime → DATETIME (yyyyMMddHHmmssSSS)</li>
 *   <li>LocalDate → DATE (yyyyMMdd)</li>
 *   <li>그 외 → STRING</li>
 * </ul>
 */
public final class NxXmlWriter {

	public static final String NAMESPACE = "http://www.nexacroplatform.com/platform/dataset";

	private static final XMLOutputFactory FACTORY = XMLOutputFactory.newFactory();
	private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
	private static final DateTimeFormatter DATE_FMT     = DateTimeFormatter.ofPattern("yyyyMMdd");

	private NxXmlWriter() {
	}

	public static void write(NxPlatformData data, OutputStream out) {
		XMLStreamWriter w = null;
		try {
			w = FACTORY.createXMLStreamWriter(out, "UTF-8");
			w.writeStartDocument("UTF-8", "1.0");
			w.writeStartElement("Root");
			w.writeDefaultNamespace(NAMESPACE);
			w.writeAttribute("ver", "4000");

			writeParameters(w, data.getVariables());
			for (NxDataset ds : data.getDatasets().values()) {
				writeDataset(w, ds);
			}

			w.writeEndElement();
			w.writeEndDocument();
			w.flush();
		} catch (XMLStreamException e) {
			throw new NxProtocolException("넥사크로 XML 생성 실패", e);
		} finally {
			if (w != null) {
				try {
					w.close();
				} catch (XMLStreamException ignore) {
					// 닫기 실패는 무시
				}
			}
		}
	}

	private static void writeParameters(XMLStreamWriter w, Map<String, String> vars) throws XMLStreamException {
		w.writeStartElement("Parameters");
		for (Map.Entry<String, String> e : vars.entrySet()) {
			w.writeStartElement("Parameter");
			w.writeAttribute("id", e.getKey());
			if (NxErrorCode.ERROR_CODE.equals(e.getKey())) {
				w.writeAttribute("type", "int");
			}
			writeText(w, e.getValue());
			w.writeEndElement();
		}
		w.writeEndElement();
	}

	private static void writeDataset(XMLStreamWriter w, NxDataset ds) throws XMLStreamException {
		w.writeStartElement("Dataset");
		w.writeAttribute("id", ds.getId());

		w.writeStartElement("ColumnInfo");
		for (NxColumn c : ds.getColumns()) {
			w.writeEmptyElement(c.isConst() ? "ConstColumn" : "Column");
			w.writeAttribute("id", c.id());
			w.writeAttribute("type", c.type());
			w.writeAttribute("size", String.valueOf(c.size() > 0 ? c.size() : defaultSize(c.type())));
			if (c.isConst()) {
				w.writeAttribute("value", c.constValue());
			}
		}
		w.writeEndElement();

		w.writeStartElement("Rows");
		for (NxDataset.Row row : ds.getRows()) {
			w.writeStartElement("Row");
			if (row.getType().getXmlValue() != null) {
				w.writeAttribute("type", row.getType().getXmlValue());
			}
			for (NxColumn c : ds.getColumns()) {
				if (c.isConst()) {
					continue;
				}
				Object v = row.get(c.id());
				if (v == null) {
					continue;   // Col 생략 = null
				}
				w.writeStartElement("Col");
				w.writeAttribute("id", c.id());
				writeText(w, format(v));
				w.writeEndElement();
			}
			w.writeEndElement();
		}
		w.writeEndElement();

		w.writeEndElement();
	}

	/** 값 → 넥사크로 컬럼 타입 */
	public static String typeOf(Object v) {
		if (v instanceof Number) {
			return "BIGDECIMAL";
		}
		if (v instanceof Date || v instanceof LocalDateTime) {
			return "DATETIME";
		}
		if (v instanceof LocalDate) {
			return "DATE";
		}
		return "STRING";
	}

	static String format(Object v) {
		if (v instanceof BigDecimal) {
			return ((BigDecimal) v).toPlainString();   // 1E+3 같은 지수 표기 방지
		}
		if (v instanceof java.sql.Date) {
			return new SimpleDateFormat("yyyyMMdd").format((Date) v) + "000000000";
		}
		if (v instanceof Date) {
			return new SimpleDateFormat("yyyyMMddHHmmssSSS").format((Date) v);
		}
		if (v instanceof LocalDateTime) {
			return ((LocalDateTime) v).format(DATETIME_FMT);
		}
		if (v instanceof LocalDate) {
			return ((LocalDate) v).format(DATE_FMT);
		}
		return String.valueOf(v);
	}

	private static int defaultSize(String type) {
		switch (type) {
			case "BIGDECIMAL": return 16;
			case "DATETIME":   return 17;
			case "DATE":       return 8;
			default:           return 256;
		}
	}

	/** XML 1.0에서 허용되지 않는 제어문자(DB에 섞여 들어온 값)를 제거하고 쓴다 → 응답 전체가 깨지는 것 방지 */
	private static void writeText(XMLStreamWriter w, String text) throws XMLStreamException {
		if (text == null) {
			return;
		}
		StringBuilder sb = null;
		for (int i = 0; i < text.length(); i++) {
			char ch = text.charAt(i);
			boolean ok = ch == 0x9 || ch == 0xA || ch == 0xD || (ch >= 0x20 && ch <= 0xD7FF) || (ch >= 0xE000 && ch <= 0xFFFD)
					|| Character.isSurrogate(ch);
			if (!ok) {
				if (sb == null) {
					sb = new StringBuilder(text.substring(0, i));
				}
				continue;
			}
			if (sb != null) {
				sb.append(ch);
			}
		}
		w.writeCharacters(sb == null ? text : sb.toString());
	}
}
