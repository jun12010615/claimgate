package cg.cmmn.nexacro;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import cg.cmmn.exception.BizException;

class NxXmlCodecTest {

	/** 넥사크로 transaction("dsMain=dsMain:U")이 보내는 형태 */
	private static final String SAVE_REQUEST = """
			<?xml version="1.0" encoding="UTF-8"?>
			<Root xmlns="http://www.nexacroplatform.com/platform/dataset">
				<Parameters>
					<Parameter id="PGM_ID">sg01_001_t</Parameter>
					<Parameter id="SEARCH_NM">홍&amp;길동</Parameter>
				</Parameters>
				<Dataset id="dsMain">
					<ColumnInfo>
						<ConstColumn id="GB" type="STRING" size="1" value="A"/>
						<Column id="SAGO_NO" type="STRING" size="20"/>
						<Column id="CHEONGGU_AMT" type="BIGDECIMAL" size="16"/>
						<Column id="BIGO" type="STRING" size="200"/>
					</ColumnInfo>
					<Rows>
						<Row type="insert">
							<Col id="CHEONGGU_AMT">1500000</Col>
							<Col id="BIGO"/>
						</Row>
						<Row type="update">
							<Col id="SAGO_NO">SG2026121100001</Col>
							<Col id="CHEONGGU_AMT">2000000.50</Col>
							<OrgRow>
								<Col id="SAGO_NO">SG2026121100001</Col>
								<Col id="CHEONGGU_AMT">1000000</Col>
							</OrgRow>
						</Row>
						<Row type="delete">
							<Col id="SAGO_NO">SG2026121100002</Col>
						</Row>
						<Row>
							<Col id="SAGO_NO">SG2026121100003</Col>
						</Row>
					</Rows>
				</Dataset>
			</Root>
			""";

	private static NxPlatformData parse(String xml) {
		return NxXmlReader.read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	@DisplayName("Parameters는 변수로, 엔티티(&amp;)는 원래 문자로 읽는다")
	void readParameters() {
		NxPlatformData pd = parse(SAVE_REQUEST);

		assertThat(pd.getVariable("PGM_ID")).isEqualTo("sg01_001_t");
		assertThat(pd.getVariable("SEARCH_NM")).isEqualTo("홍&길동");
	}

	@Test
	@DisplayName("행 상태(insert/update/delete/normal)와 OrgRow 원본값을 읽는다")
	void readRowsWithRowTypeAndOrgRow() {
		List<Map<String, Object>> rows = parse(SAVE_REQUEST).getDataset("dsMain").toRowMaps();

		assertThat(rows).extracting(r -> r.get(NxDataset.ROWTYPE_KEY)).containsExactly("I", "U", "D", "N");

		Map<String, Object> updated = rows.get(1);
		assertThat(updated.get("CHEONGGU_AMT")).isEqualTo(new BigDecimal("2000000.50"));
		@SuppressWarnings("unchecked")
		Map<String, Object> org = (Map<String, Object>) updated.get(NxDataset.ORG_KEY);
		assertThat(org.get("CHEONGGU_AMT")).isEqualTo(new BigDecimal("1000000"));
	}

	@Test
	@DisplayName("Col 생략은 null, 빈 문자 Col은 \"\", ConstColumn 값은 모든 행에 채운다")
	void readNullEmptyAndConst() {
		Map<String, Object> inserted = parse(SAVE_REQUEST).getDataset("dsMain").toRowMaps().get(0);

		assertThat(inserted).containsEntry("SAGO_NO", null);
		assertThat(inserted.get("BIGO")).isEqualTo("");
		assertThat(inserted.get("GB")).isEqualTo("A");
		assertThat(inserted.get("CHEONGGU_AMT")).isEqualTo(new BigDecimal("1500000"));
	}

	@Test
	@DisplayName("XXE: DOCTYPE/외부 엔티티가 있으면 파싱을 거부한다")
	void rejectXxe() {
		String xxe = """
				<?xml version="1.0"?>
				<!DOCTYPE Root [<!ENTITY xxe SYSTEM "file:///C:/Windows/win.ini">]>
				<Root><Parameters><Parameter id="A">&xxe;</Parameter></Parameters></Root>
				""";

		assertThatThrownBy(() -> parse(xxe)).isInstanceOf(NxProtocolException.class);
	}

	@Test
	@DisplayName("숫자 컬럼에 숫자가 아닌 값이 오면 예외 (0으로 바꿔 저장하지 않음)")
	void rejectInvalidNumber() {
		String bad = SAVE_REQUEST.replace("1500000", "15만원");

		assertThatThrownBy(() -> parse(bad))
				.isInstanceOf(NxProtocolException.class)
				.hasMessageContaining("CHEONGGU_AMT");
	}

	@Test
	@DisplayName("알 수 없는 Row type은 무시하지 않고 예외 (저장 누락 방지)")
	void rejectUnknownRowType() {
		String bad = SAVE_REQUEST.replace("type=\"delete\"", "type=\"remove\"");

		assertThatThrownBy(() -> parse(bad)).isInstanceOf(NxProtocolException.class);
	}

	@Test
	@DisplayName("응답: 타입 추론, null은 Col 생략, 특수문자·제어문자 처리 후 다시 읽으면 같은 값")
	void writeThenReadRoundTrip() throws Exception {
		Map<String, Object> row1 = new LinkedHashMap<>();
		row1.put("SAGO_NO", "SG2026121100001");
		row1.put("PIBOHEOMJA_NM", "홍길동 <VIP> & \"주\"\u0001");
		row1.put("CHEONGGU_AMT", new BigDecimal("1E+3"));
		row1.put("INS_DT", Timestamp.valueOf(LocalDateTime.of(2026, 12, 11, 9, 30, 15, 123_000_000)));
		row1.put("BIGO", null);
		row1.put("_ROWTYPE", "N");
		Map<String, Object> row2 = new LinkedHashMap<>();
		row2.put("SAGO_NO", "SG2026121100002");
		row2.put("BIGO", "두 번째 행에만 값");

		MockHttpServletResponse http = new MockHttpServletResponse();
		new NxResponse().setDataSet(List.of(row1, row2), "dsResult").sendPlatformData(http);

		assertThat(http.getContentType()).startsWith("text/xml");
		NxPlatformData pd = parse(http.getContentAsString(StandardCharsets.UTF_8));
		assertThat(pd.getVariable(NxErrorCode.ERROR_CODE)).isEqualTo("0");
		NxDataset ds = pd.getDataset("dsResult");
		assertThat(ds.getColumn("CHEONGGU_AMT").type()).isEqualTo("BIGDECIMAL");
		assertThat(ds.getColumn("INS_DT").type()).isEqualTo("DATETIME");
		assertThat(ds.getColumn("BIGO").type()).isEqualTo("STRING");
		assertThat(ds.getColumn("_ROWTYPE")).as("내부 키는 내보내지 않음").isNull();

		List<Map<String, Object>> rows = ds.toRowMaps();
		assertThat(rows.get(0).get("PIBOHEOMJA_NM")).isEqualTo("홍길동 <VIP> & \"주\"");
		assertThat(rows.get(0).get("CHEONGGU_AMT")).isEqualTo(new BigDecimal("1000"));
		assertThat(rows.get(0).get("INS_DT")).isEqualTo("20261211093015123");
		assertThat(rows.get(0).get("BIGO")).isNull();
		assertThat(rows.get(1).get("BIGO")).isEqualTo("두 번째 행에만 값");
	}

	@Test
	@DisplayName("예외 응답: 업무예외는 메시지 그대로(-111), 그 외는 원문 숨기고 오류번호(-1)")
	void sendException() throws Exception {
		MockHttpServletResponse biz = new MockHttpServletResponse();
		new NxResponse().sendException(biz, new BizException("화면오픈기간이 아닙니다."));
		NxPlatformData bizPd = parse(biz.getContentAsString(StandardCharsets.UTF_8));
		assertThat(bizPd.getVariable(NxErrorCode.ERROR_CODE)).isEqualTo("-111");
		assertThat(bizPd.getVariable(NxErrorCode.ERROR_MSG)).isEqualTo("화면오픈기간이 아닙니다.");

		MockHttpServletResponse sys = new MockHttpServletResponse();
		new NxResponse().sendException(sys, new IllegalStateException("ORA-00942: table or view does not exist"));
		NxPlatformData sysPd = parse(sys.getContentAsString(StandardCharsets.UTF_8));
		assertThat(sysPd.getVariable(NxErrorCode.ERROR_CODE)).isEqualTo("-1");
		assertThat(sysPd.getVariable(NxErrorCode.ERROR_MSG))
				.startsWith("서버 오류가 발생했습니다. (오류번호: ")
				.doesNotContain("ORA-");
	}
}
