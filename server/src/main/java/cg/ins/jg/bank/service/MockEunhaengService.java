package cg.ins.jg.bank.service;

import java.util.Map;

import cg.cmmn.session.SessionUser;

/**
 * 모의 은행 (시연·테스트용). 운영에서는 globals.properties bank.mock.enabled=false 로 막는다.
 *
 * 실제라면: 은행 전송(지급요청 파일) → 은행이 이체 → 처리결과 파일 수신 → JG_EUNHAENG_RSLT_M 적재.
 * 이 서비스는 "처리결과 파일 수신·적재"를 흉내 낸다 (요청 금액 그대로, 전송일에 성공).
 */
public interface MockEunhaengService {

	/*
	 * 저장 : 지급요청(02) 중 결과가 없는 건을 성공 처리한 것으로 기록. 반환: 처리 건수
	 */
	int saveCheori(Map<String, Object> param, SessionUser user);
}
