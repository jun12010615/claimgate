package cg.cmmn.nexacro;

import java.io.InputStream;
import java.math.BigDecimal;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * <pre>
 * @title   넥사크로 Dataset XML 파서
 * @desc    X-API 없이 넥사크로 transaction 요청(nDataType=0, XML)을 읽는다.
 * </pre>
 *
 * <pre>
 * &lt;Root xmlns="http://www.nexacroplatform.com/platform/dataset"&gt;
 *   &lt;Parameters&gt;
 *     &lt;Parameter id="PGM_ID"&gt;sg01_001_t&lt;/Parameter&gt;
 *   &lt;/Parameters&gt;
 *   &lt;Dataset id="dsMain"&gt;
 *     &lt;ColumnInfo&gt;
 *       &lt;ConstColumn id="GB" type="STRING" size="1" value="A"/&gt;
 *       &lt;Column id="SAGO_NO" type="STRING" size="20"/&gt;
 *     &lt;/ColumnInfo&gt;
 *     &lt;Rows&gt;
 *       &lt;Row type="update"&gt;
 *         &lt;Col id="SAGO_NO"&gt;SG2026121100001&lt;/Col&gt;
 *         &lt;OrgRow&gt;&lt;Col id="SAGO_NO"&gt;...&lt;/Col&gt;&lt;/OrgRow&gt;
 *       &lt;/Row&gt;
 *     &lt;/Rows&gt;
 *   &lt;/Dataset&gt;
 * &lt;/Root&gt;
 * </pre>
 *
 * 값 규칙
 * <ul>
 *   <li>Col 요소가 없으면 null, 빈 요소(&lt;Col id="X"/&gt;)는 숫자 컬럼이면 null, 문자 컬럼이면 ""</li>
 *   <li>숫자 컬럼(INT/BIGDECIMAL/FLOAT)은 BigDecimal로 변환 (금액 계산에 double 금지)</li>
 *   <li>날짜 컬럼은 문자열(YYYYMMDD...) 그대로 둔다 → DB도 CHAR(8) 규칙</li>
 * </ul>
 *
 * 보안
 * <ul>
 *   <li>DTD·외부 엔티티 비활성화 (XXE 차단)</li>
 *   <li>요청 크기는 호출하는 쪽(NxRequest)에서 제한</li>
 * </ul>
 */
public final class NxXmlReader {

	private static final XMLInputFactory FACTORY = createFactory();

	private NxXmlReader() {
	}

	private static XMLInputFactory createFactory() {
		XMLInputFactory f = XMLInputFactory.newFactory();
		f.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
		f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
		f.setProperty(XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.FALSE);
		f.setProperty(XMLInputFactory.IS_COALESCING, Boolean.TRUE);
		return f;
	}

	public static NxPlatformData read(InputStream in) {
		XMLStreamReader r = null;
		try {
			r = FACTORY.createXMLStreamReader(in, "UTF-8");
			NxPlatformData data = new NxPlatformData();

			while (r.hasNext()) {
				int ev = r.next();
				if (ev == XMLStreamConstants.DTD) {
					throw new NxProtocolException("DTD는 허용되지 않습니다.");
				}
				if (ev != XMLStreamConstants.START_ELEMENT) {
					continue;
				}
				switch (r.getLocalName()) {
					case "Parameter":
						data.setVariable(requiredAttr(r, "id"), r.getElementText());
						break;
					case "Dataset":
						data.addDataset(readDataset(r));
						break;
					default:
						break;
				}
			}
			return data;
		} catch (XMLStreamException e) {
			throw new NxProtocolException("넥사크로 XML 파싱 실패", e);
		} finally {
			closeQuietly(r);
		}
	}

	/** 현재 위치: &lt;Dataset&gt; 시작. 종료 위치: &lt;/Dataset&gt; */
	private static NxDataset readDataset(XMLStreamReader r) throws XMLStreamException {
		NxDataset ds = new NxDataset(requiredAttr(r, "id"));

		while (r.hasNext()) {
			int ev = r.next();
			if (ev == XMLStreamConstants.END_ELEMENT && "Dataset".equals(r.getLocalName())) {
				return ds;
			}
			if (ev != XMLStreamConstants.START_ELEMENT) {
				continue;
			}
			switch (r.getLocalName()) {
				case "Column":
					ds.addColumn(new NxColumn(requiredAttr(r, "id"), typeAttr(r), sizeAttr(r)));
					break;
				case "ConstColumn":
					ds.addColumn(new NxColumn(requiredAttr(r, "id"), typeAttr(r), sizeAttr(r), nvl(r.getAttributeValue(null, "value"))));
					break;
				case "Row":
					readRow(r, ds);
					break;
				default:
					break;
			}
		}
		throw new NxProtocolException("Dataset 종료 태그가 없습니다: " + ds.getId());
	}

	/** 현재 위치: &lt;Row&gt; 시작. 종료 위치: &lt;/Row&gt; */
	private static void readRow(XMLStreamReader r, NxDataset ds) throws XMLStreamException {
		NxDataset.Row row = ds.addRow(NxRowType.fromXml(r.getAttributeValue(null, "type")));
		boolean inOrgRow = false;

		while (r.hasNext()) {
			int ev = r.next();
			if (ev == XMLStreamConstants.END_ELEMENT) {
				String name = r.getLocalName();
				if ("Row".equals(name)) {
					return;
				}
				if ("OrgRow".equals(name)) {
					inOrgRow = false;
				}
				continue;
			}
			if (ev != XMLStreamConstants.START_ELEMENT) {
				continue;
			}
			if ("OrgRow".equals(r.getLocalName())) {
				inOrgRow = true;
			} else if ("Col".equals(r.getLocalName())) {
				String colId = requiredAttr(r, "id");
				Object value = convert(ds.getColumn(colId), r.getElementText());
				if (inOrgRow) {
					row.setOrg(colId, value);
				} else {
					row.set(colId, value);
				}
			}
		}
		throw new NxProtocolException("Row 종료 태그가 없습니다: " + ds.getId());
	}

	/** 컬럼 타입에 맞게 값 변환 */
	static Object convert(NxColumn column, String text) {
		if (column == null) {
			throw new NxProtocolException("ColumnInfo에 없는 컬럼입니다.");
		}
		if (column.isNumeric()) {
			if (text == null || text.isBlank()) {
				return null;
			}
			try {
				return new BigDecimal(text.trim());
			} catch (NumberFormatException e) {
				throw new NxProtocolException("숫자 컬럼 값이 올바르지 않습니다: " + column.id(), e);
			}
		}
		return text;
	}

	private static String requiredAttr(XMLStreamReader r, String name) {
		String v = r.getAttributeValue(null, name);
		if (v == null || v.isEmpty()) {
			throw new NxProtocolException(r.getLocalName() + " 요소에 " + name + " 속성이 없습니다.");
		}
		return v;
	}

	private static String typeAttr(XMLStreamReader r) {
		String v = r.getAttributeValue(null, "type");
		return (v == null || v.isEmpty()) ? "STRING" : v.toUpperCase();
	}

	private static int sizeAttr(XMLStreamReader r) {
		String v = r.getAttributeValue(null, "size");
		try {
			return (v == null || v.isEmpty()) ? 0 : Integer.parseInt(v.trim());
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static String nvl(String v) {
		return v == null ? "" : v;
	}

	private static void closeQuietly(XMLStreamReader r) {
		if (r != null) {
			try {
				r.close();
			} catch (XMLStreamException ignore) {
				// 닫기 실패는 무시
			}
		}
	}
}
