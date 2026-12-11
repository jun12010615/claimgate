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
	 * AI 검토 요청 (트랜잭션 없음: AI 호출 중에는 DB 커넥션을 잡지 않고, 결과 저장만 짧은 트랜잭션).
	 * 반환은 selectAi와 같고, M.CACHE_YN = Y 이면 같은 입력의 이전 결과를 돌려준 것
	 */
	Map<String, Object> requestAi(Map<String, Object> map, SessionUser user);
}
