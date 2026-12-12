package cg.ins.cmmn.cheombu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.cmmn.nexacro.NxXmlReader;
import cg.test.NxTestSupport;

/**
 * 사고 첨부 서류 시나리오
 *
 * seed: SG2026120100001 접수(10) / SG2026120300003 배정(20, A0001) / SG2026120400004 심사중(30, A0001)
 *       SG2026120500005 결재요청(40, 심사자 A0002 T1)
 */
class CheombuFlowTest extends NxTestSupport {

	private static final String JEOPSU  = "SG2026120100001";
	private static final String BAEJEONG = "SG2026120300003";
	private static final String SIMSA   = "SG2026120400004";
	private static final String YOCHEONG = "SG2026120500005";

	private static final byte[] PDF = "%PDF-1.4\n1 0 obj << >> endobj\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
	private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

	@Autowired
	private FileStore store;

	/* ------------------------------------------------------------------ 도우미 */

	private int fileSeq;

	private MockMultipartFile file(String nm, byte[] data) {
		return new MockMultipartFile("file" + (fileSeq++), nm, "application/octet-stream", data);
	}

	private NxPlatformData upload(String pgm, MockHttpSession s, String sagoNo, String seoryu, MockMultipartFile... files) throws Exception {
		MockMultipartHttpServletRequestBuilder b = multipart("/" + pgm + "/saveCheombu.do");
		b.session(s).param("PGM_ID", pgm).param("SAGO_NO", sagoNo);
		if (seoryu != null) {
			b.param("SEORYU_CD", seoryu);
		}
		for (MockMultipartFile f : files) {
			b.file(f);
		}
		byte[] body = mvc.perform(b).andReturn().getResponse().getContentAsByteArray();
		return NxXmlReader.read(new ByteArrayInputStream(body));
	}

	private NxPlatformData list(String pgm, MockHttpSession s, String sagoNo) throws Exception {
		return call("/" + pgm + "/selectCheombu.do", nxParams("PGM_ID", pgm, "SAGO_NO", sagoNo), s);
	}

	private MockHttpServletResponse download(String pgm, MockHttpSession s, String sagoNo, Object no) throws Exception {
		return mvc.perform(post("/" + pgm + "/downloadCheombu.do").session(s)
				.param("PGM_ID", pgm).param("SAGO_NO", sagoNo).param("CHEOMBU_NO", String.valueOf(no))).andReturn().getResponse();
	}

	private static void assertOk(NxPlatformData pd) {
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
	}

	private int dbCnt() {
		return jdbc.queryForObject("SELECT COUNT(*) FROM SG_CHEOMBU_M", Integer.class);
	}

	private static String sha256(byte[] b) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
	}

	/* ------------------------------------------------------------------ 업로드·목록·다운로드 */

	@Test
	@DisplayName("접수담당 업로드 → 디스크(UUID 경로)·DB(해시)·목록, 다운로드하면 같은 내용 + 한글 이름 + 접속기록 D")
	void uploadListDownload() throws Exception {
		MockHttpSession r = login("R0001");

		NxPlatformData up = upload("sg01_001_t", r, JEOPSU, "01", file("진단서 2026.pdf", PDF));

		assertOk(up);
		List<Map<String, Object>> l = rows(up, "dsCheombu");
		assertThat(l).hasSize(1);
		assertThat(l.get(0)).containsEntry("FILE_NM", "진단서 2026.pdf").containsEntry("SEORYU_CD", "01").containsEntry("MY_YN", "Y");
		assertThat(up.getVariable("CAN_UPLOAD_YN")).isEqualTo("Y");

		Map<String, Object> db = jdbc.queryForMap("SELECT SAVE_PATH, FILE_HASH, FILE_SIZE, INS_PGM, INS_ID FROM SG_CHEOMBU_M");
		assertThat((String) db.get("SAVE_PATH")).matches("\\d{6}/[0-9a-f]{32}");   // 사용자 파일 이름이 경로에 없음
		assertThat(db.get("FILE_HASH")).isEqualTo(sha256(PDF));
		assertThat(db).containsEntry("INS_PGM", "sg01_001_t").containsEntry("INS_ID", "R0001");
		assertThat(Files.readAllBytes(store.resolve((String) db.get("SAVE_PATH")))).isEqualTo(PDF);

		MockHttpServletResponse res = download("sg01_001_t", r, JEOPSU, l.get(0).get("CHEOMBU_NO"));
		assertThat(res.getStatus()).isEqualTo(200);
		assertThat(res.getContentAsByteArray()).isEqualTo(PDF);
		assertThat(res.getContentType()).startsWith("application/octet-stream");
		assertThat(res.getHeader("Content-Disposition")).startsWith("attachment").contains("filename*=UTF-8''");
		assertThat(res.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");

		Map<String, Object> log = jdbc.queryForMap("SELECT SUHAENG_GB, RSLT_CD, DAESANG_INFO, RSLT_CNT FROM CM_JEOPSOK_LOG_H "
				+ "WHERE REQ_URL LIKE '%downloadCheombu%'");
		assertThat(log.get("SUHAENG_GB")).isEqualTo("D");
		assertThat(log.get("RSLT_CD").toString()).isEqualTo("0");
		assertThat((String) log.get("DAESANG_INFO")).contains(JEOPSU);
		assertThat(log.get("RSLT_CNT").toString()).isEqualTo("1");
	}

	@Test
	@DisplayName("여러 파일 한 번에, 경로가 붙은 이름은 마지막 부분만 (../ 경로 조작 무력화), 목록 건수가 사고 목록에 표시")
	void multipleAndPathName() throws Exception {
		MockHttpSession r = login("R0001");

		NxPlatformData up = upload("sg01_001_t", r, JEOPSU, "03",
				file("../../../windows/evil.png", PNG), file("C:\\Users\\me\\사진.jpg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}));

		assertOk(up);
		assertThat(rows(up, "dsCheombu")).extracting(x -> x.get("FILE_NM")).containsExactlyInAnyOrder("evil.png", "사진.jpg");
		for (String p : jdbc.queryForList("SELECT SAVE_PATH FROM SG_CHEOMBU_M", String.class)) {
			assertThat(Files.exists(store.resolve(p))).isTrue();
		}
		Object cnt = rows(call("/sg01_001_t/selectMain.do", nxParams("PGM_ID", "sg01_001_t", "SAGO_NO", JEOPSU,
				"JEOPSU_DT_FROM", "20260101", "JEOPSU_DT_TO", "20261231"), r), "dsResult").stream()
				.filter(x -> JEOPSU.equals(x.get("SAGO_NO"))).findFirst().orElseThrow().get("CHEOMBU_CNT");
		assertThat(String.valueOf(cnt)).isEqualTo("2");
	}

	@Test
	@DisplayName("검증: 확장자·내용 불일치(이름만 .pdf)·빈 파일·10MB 초과·개수 초과·서류 구분 없음 → 아무것도 저장 안 함")
	void rejects() throws Exception {
		MockHttpSession r = login("R0001");

		assertThat(errorMsg(upload("sg01_001_t", r, JEOPSU, "01", file("run.exe", PDF)))).contains("올릴 수 없는 파일 형식");
		assertThat(errorMsg(upload("sg01_001_t", r, JEOPSU, "01", file("진단서.pdf", PNG)))).contains("확장자(.pdf)와 맞지 않습니다");
		assertThat(errorMsg(upload("sg01_001_t", r, JEOPSU, "01", file("빈.pdf", new byte[0])))).contains("빈 파일");
		byte[] big = new byte[10 * 1024 * 1024 + 1];
		System.arraycopy(PDF, 0, big, 0, PDF.length);
		assertThat(errorMsg(upload("sg01_001_t", r, JEOPSU, "01", file("큰.pdf", big)))).contains("10MB까지");
		MockMultipartFile[] six = new MockMultipartFile[6];
		for (int i = 0; i < 6; i++) {
			six[i] = file("f" + i + ".pdf", PDF);
		}
		assertThat(errorMsg(upload("sg01_001_t", r, JEOPSU, "01", six))).contains("5개까지");
		assertThat(errorMsg(upload("sg01_001_t", r, JEOPSU, null, file("a.pdf", PDF)))).contains("서류 구분");
		assertThat(errorMsg(upload("sg01_001_t", r, JEOPSU, "77", file("a.pdf", PDF)))).contains("서류 구분");
		// 정상 파일 + 잘못된 파일 → 정상 파일도 저장하지 않음
		assertThat(errorMsg(upload("sg01_001_t", r, JEOPSU, "01", file("ok.pdf", PDF), file("bad.pdf", PNG)))).contains("맞지 않습니다");

		assertThat(dbCnt()).isZero();
	}

	@Test
	@DisplayName("DB 저장이 실패하면 이미 디스크에 쓴 파일도 지운다 (롤백 정리)")
	void rollbackDeletesFiles() throws Exception {
		jdbc.execute("ALTER TABLE SG_CHEOMBU_M ADD CONSTRAINT CK_TEST_BOOM CHECK (FILE_NM <> 'boom.pdf')");
		Path dir = store.resolve(java.time.YearMonth.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMM")));
		long before = Files.exists(dir) ? Files.list(dir).count() : 0;

		NxPlatformData up = upload("sg01_001_t", login("R0001"), JEOPSU, "01", file("ok.pdf", PDF), file("boom.pdf", PDF));

		assertThat(errorCode(up)).isNotEqualTo(NxErrorCode.OK);
		assertThat(dbCnt()).isZero();
		assertThat(Files.exists(dir) ? Files.list(dir).count() : 0).isEqualTo(before);
	}

	/* ------------------------------------------------------------------ 권한·상태 */

	@Test
	@DisplayName("화면별 권한: 접수담당 10·20만, 사정사 자기 건 20·30만, 결재요청 후 누구도 못 바꿈, 팀장·관리자는 보기만")
	void permissions() throws Exception {
		MockHttpSession r = login("R0001");
		MockHttpSession a1 = login("A0001");

		assertOk(upload("sg01_001_t", r, BAEJEONG, "01", file("a.pdf", PDF)));
		assertThat(errorMsg(upload("sg01_001_t", r, SIMSA, "01", file("a.pdf", PDF)))).contains("지금은 서류를 올리거나 지울 수 없습니다");
		assertOk(upload("ss01_001_t", a1, SIMSA, "02", file("영수증.pdf", PDF)));
		assertThat(errorMsg(upload("ss01_001_t", login("A0002"), SIMSA, "01", file("a.pdf", PDF)))).contains("대상이 없거나 권한이 없습니다");
		assertThat(errorMsg(upload("ss01_001_t", login("A0002"), YOCHEONG, "01", file("a.pdf", PDF)))).contains("결재요청 이후에는");

		// 팀장: 사고 접수 화면에서 보기만
		NxPlatformData m = list("sg01_001_t", login("M0001"), BAEJEONG);
		assertOk(m);
		assertThat(m.getVariable("CAN_UPLOAD_YN")).isEqualTo("N");
		assertThat(errorMsg(upload("sg01_001_t", login("M0001"), BAEJEONG, "01", file("a.pdf", PDF)))).contains("지금은 서류를");

		// 관리자: 심사 화면에서 보기만
		NxPlatformData z = list("ss01_001_t", login("Z0001"), SIMSA);
		assertThat(rows(z, "dsCheombu")).hasSize(1);
		assertThat(z.getVariable("CAN_UPLOAD_YN")).isEqualTo("N");
	}

	@Test
	@DisplayName("결재 화면: 자기 팀 팀장만 보고 내려받음, 다른 팀·다른 사고 번호로는 못 받음")
	void gyeoljaeScope() throws Exception {
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '30' WHERE SAGO_NO = ?", YOCHEONG);
		assertOk(upload("ss01_001_t", login("A0002"), YOCHEONG, "01", file("진단서.pdf", PDF)));
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '40' WHERE SAGO_NO = ?", YOCHEONG);
		Object no = jdbc.queryForObject("SELECT CHEOMBU_NO FROM SG_CHEOMBU_M", Object.class);

		MockHttpSession m = login("M0001");
		assertThat(rows(list("ss01_002_t", m, YOCHEONG), "dsCheombu")).hasSize(1);
		assertThat(download("ss01_002_t", m, YOCHEONG, no).getContentAsByteArray()).isEqualTo(PDF);
		assertThat(download("ss01_002_t", m, SIMSA, no).getStatus()).isEqualTo(404);          // 사고번호 바꿔치기

		jdbc.update("UPDATE CM_USER_M SET TEAM_CD = 'T2' WHERE USER_NO = 'A0002'");
		MockHttpSession m2 = login("M0001");
		assertThat(errorMsg(list("ss01_002_t", m2, YOCHEONG))).contains("대상이 없거나 권한이 없습니다");
		MockHttpServletResponse res = download("ss01_002_t", m2, YOCHEONG, no);
		assertThat(res.getStatus()).isEqualTo(404);
		assertThat(res.getContentAsString(StandardCharsets.UTF_8)).contains("대상이 없거나 권한이 없습니다");
	}

	@Test
	@DisplayName("삭제: 올린 본인만, 표시만 하고 파일은 보존, 결재요청 후에는 불가")
	void delete() throws Exception {
		MockHttpSession r = login("R0001");
		assertOk(upload("sg01_001_t", r, BAEJEONG, "01", file("a.pdf", PDF)));
		Object no = jdbc.queryForObject("SELECT CHEOMBU_NO FROM SG_CHEOMBU_M", Object.class);
		String path = jdbc.queryForObject("SELECT SAVE_PATH FROM SG_CHEOMBU_M", String.class);

		// 담당 사정사도 남이 올린 건 못 지움
		assertThat(errorMsg(call("/ss01_001_t/deleteCheombu.do", nxParams("PGM_ID", "ss01_001_t", "SAGO_NO", BAEJEONG,
				"CHEOMBU_NO", String.valueOf(no)), login("A0001")))).contains("본인이 올린 서류만");

		NxPlatformData d = call("/sg01_001_t/deleteCheombu.do", nxParams("PGM_ID", "sg01_001_t", "SAGO_NO", BAEJEONG,
				"CHEOMBU_NO", String.valueOf(no)), r);
		assertOk(d);
		assertThat(rows(d, "dsCheombu")).isEmpty();
		assertThat(jdbc.queryForMap("SELECT DEL_YN, DEL_ID FROM SG_CHEOMBU_M")).containsEntry("DEL_YN", "Y").containsEntry("DEL_ID", "R0001");
		assertThat(Files.exists(store.resolve(path))).isTrue();
		assertThat(download("sg01_001_t", r, BAEJEONG, no).getStatus()).isEqualTo(404);

		// 결재요청 이후: 사정사 자기 건이라도 삭제 불가
		MockHttpSession a1 = login("A0001");
		assertOk(upload("ss01_001_t", a1, SIMSA, "01", file("b.pdf", PDF)));
		Object no2 = jdbc.queryForObject("SELECT MAX(CHEOMBU_NO) FROM SG_CHEOMBU_M", Object.class);
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '40' WHERE SAGO_NO = ?", SIMSA);
		assertThat(errorMsg(call("/ss01_001_t/deleteCheombu.do", nxParams("PGM_ID", "ss01_001_t", "SAGO_NO", SIMSA,
				"CHEOMBU_NO", String.valueOf(no2)), a1))).contains("결재요청 이후에는");
	}

	@Test
	@DisplayName("무결성: 디스크의 파일이 바뀌면 내려주지 않고 접속기록에 오류로 남김")
	void tamperedNotServed() throws Exception {
		MockHttpSession r = login("R0001");
		assertOk(upload("sg01_001_t", r, JEOPSU, "01", file("a.pdf", PDF)));
		Object no = jdbc.queryForObject("SELECT CHEOMBU_NO FROM SG_CHEOMBU_M", Object.class);
		Files.write(store.resolve(jdbc.queryForObject("SELECT SAVE_PATH FROM SG_CHEOMBU_M", String.class)),
				"%PDF-tampered".getBytes(StandardCharsets.US_ASCII));

		MockHttpServletResponse res = download("sg01_001_t", r, JEOPSU, no);

		assertThat(res.getStatus()).isEqualTo(404);
		assertThat(res.getContentAsString(StandardCharsets.UTF_8)).contains("손상");
		assertThat(jdbc.queryForObject("SELECT RSLT_CD FROM CM_JEOPSOK_LOG_H WHERE REQ_URL LIKE '%downloadCheombu%'", Integer.class))
				.isEqualTo(NxErrorCode.BIZ_ERROR);
	}
}
