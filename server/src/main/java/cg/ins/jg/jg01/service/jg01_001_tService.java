package cg.ins.jg.jg01.service;

import java.util.List;
import java.util.Map;

import cg.cmmn.session.SessionUser;

/**
 * 지급 현황·대사 (jg01_001_t) — 화면 버튼과 일일 배치가 같은 서비스를 쓴다
 */
public interface jg01_001_tService {

	/*
	 * 조회 : 지급 현황 (팀장은 자기 팀 심사 건, 관리자는 전체)
	 */
	List<Map<String, Object>> selectMain(Map<String, Object> map);

	/*
	 * 조회 : 기준일 대사 결과 (이상 건 먼저)
	 */
	List<Map<String, Object>> selectDaesa(Map<String, Object> map);

	/*
	 * 조회 : 기준일 대사 실행 요약 (실행 전이면 빈 목록)
	 */
	List<Map<String, Object>> selectDaesaM(Map<String, Object> map);

	/*
	 * 저장 : 은행 전송 (지급대기 01 → 지급요청 02, 전송일 = 오늘). 반환: 전송 건수
	 */
	int saveSend(Map<String, Object> param, SessionUser user);

	/*
	 * 저장 : 일일 대사 (기준일 DAESA_DT). 같은 날짜로 다시 실행해도 결과가 같다 (재실행 가능)
	 * 반환: DAESA_DT, CHONG_CNT, ILCHI_CNT, ICHANG_CNT, WANRYO_CNT(이번 실행에서 지급완료로 확정한 건수)
	 */
	Map<String, Object> saveDaesa(Map<String, Object> param, SessionUser user);
}
