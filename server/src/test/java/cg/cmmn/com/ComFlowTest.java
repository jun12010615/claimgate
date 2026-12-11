package cg.cmmn.com;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.test.NxTestSupport;

class ComFlowTest extends NxTestSupport {

	private static final String COM_CODE = "/com/com/selectComCode.do";
	private static final String LIST     = "/com/com/selectList.do";

	@Test
	@DisplayName("공통코드: 여러 그룹을 한 번에, 그룹·정렬순으로")
	void comCode() throws Exception {
		NxPlatformData pd = call(COM_CODE, nxParams("GROUP_CDS", "SG030,SG020"), login("R0001"));

		List<Map<String, Object>> rows = rows(pd, "dsResult");
		assertThat(rows).extracting(r -> r.get("GROUP_CD") + ":" + r.get("COM_CD"))
				.startsWith("SG020:01").endsWith("SG030:L", "SG030:M", "SG030:H");
	}

	@Test
	@DisplayName("공통코드: 그룹 형식이 아니면 거부 (SQL 조각 주입 시도)")
	void comCodeInvalidGroup() throws Exception {
		NxPlatformData pd = call(COM_CODE, nxParams("GROUP_CDS", "SG010') OR ('1'='1"), login("R0001"));

		assertThat(errorMsg(pd)).isEqualTo("공통코드 그룹이 올바르지 않습니다.");
	}

	@Test
	@DisplayName("사정사 검색: 팀장은 자기 팀만, 업무량(진행 건수) 적은 순")
	void sajeongsaByTeamjang() throws Exception {
		NxPlatformData pd = call(LIST, nxParams("SQL_ID", "PopMapper.selectSajeongsa"), login("M0001"));

		List<Map<String, Object>> rows = rows(pd, "dsResult");
		assertThat(rows).extracting(r -> r.get("USER_NO")).containsExactly("A0002", "A0001");
		assertThat(rows.get(0)).containsEntry("TEAM_NM", "자동차심사1팀").doesNotContainKey("PASSWORD_HASH");
	}

	@Test
	@DisplayName("사정사 검색: 관리자는 전체, 접수담당은 조회 불가, 이름 앞부분 검색")
	void sajeongsaScope() throws Exception {
		assertThat(rows(call(LIST, nxParams("SQL_ID", "PopMapper.selectSajeongsa"), login("Z0001")), "dsResult")).hasSize(3);
		assertThat(rows(call(LIST, nxParams("SQL_ID", "PopMapper.selectSajeongsa"), login("R0001")), "dsResult")).isEmpty();
		assertThat(rows(call(LIST, nxParams("SQL_ID", "PopMapper.selectSajeongsa", "SEARCH", "최"), login("Z0001")), "dsResult"))
				.extracting(r -> r.get("USER_NO")).containsExactly("A0003");
	}

	@ParameterizedTest(name = "차단: {0}")
	@ValueSource(strings = {
		  "LoginMapper.selectUser"           // 비밀번호 해시 유출 시도
		, "sg01_001_tMapper.updateMain"      // 화면 서비스(권한 검증) 우회 시도
		, "PopMapper.notExists"              // 없는 쿼리
		, "PopMapper.selectSajeongsa;DROP"   // 형식 위반
	})
	@DisplayName("공통 조회 SQL_ID 화이트리스트: 허용 네임스페이스의 실제 SELECT만")
	void blockedSqlId(String sqlId) throws Exception {
		NxPlatformData pd = call(LIST, nxParams("SQL_ID", sqlId, "USER_NO", "M0001"), login("M0001"));

		assertThat(errorCode(pd)).isEqualTo(NxErrorCode.BIZ_ERROR);
		assertThat(errorMsg(pd)).isEqualTo("허용되지 않은 조회입니다.");
		assertThat(pd.getDataset("dsResult")).isNull();
	}
}
