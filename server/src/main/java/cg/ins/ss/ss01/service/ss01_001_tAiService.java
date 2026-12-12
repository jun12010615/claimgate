package cg.ins.ss.ss01.service;

import java.util.Map;

import cg.cmmn.session.SessionUser;

/**
 * 심사 등록 > AI 심사 보조
 */
public interface ss01_001_tAiService {

	/** 최근 AI 검토 결과. 반환: { M: 마스터(없으면 null), D: 항목 목록 } */
	Map<String, Object> selectAi(Map<String, Object> map, SessionUser user);

	/**
	 * 사고의 최근 AI 검토 결과 (selectAi와 같은 형식). <b>권한 확인을 하지 않는다</b> →
	 * 다른 화면 서비스가 자기 기준으로 권한을 확인한 뒤에만 호출 (예: 결재 화면 = 팀장 자기 팀)
	 */
	Map<String, Object> selectAiResult(String sagoNo, SessionUser user);

	/**
	 * 항목 평가 저장 (담당 사정사). PYEONGGA_CD 01 도움됨 / 02 틀림 / 빈 값 = 평가 취소
	 * 입력: SAGO_NO, GEOMTO_NO, ITEM_SEQ, PYEONGGA_CD
	 */
	void saveAiPyeongga(Map<String, Object> map, SessionUser user);

	/**
	 * 항목 평가 저장. <b>권한 확인을 하지 않는다</b> → 다른 화면 서비스가 자기 기준으로 확인한 뒤 호출 (예: 결재 화면 팀장).
	 * pgmId = 평가한 화면 (서버가 정함)
	 */
	void saveAiPyeonggaFor(String sagoNo, Map<String, Object> map, String pgmId);

	/**
	 * AI 검토 요청 (트랜잭션 없음: AI 호출 중에는 DB 커넥션을 잡지 않고, 결과 저장만 짧은 트랜잭션).
	 * 반환은 selectAi와 같고, M.CACHE_YN = Y 이면 같은 입력의 이전 결과를 돌려준 것
	 */
	Map<String, Object> requestAi(Map<String, Object> map, SessionUser user);
}
