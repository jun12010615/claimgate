package cg.ins.ss.ss01.service;

import java.util.List;
import java.util.Map;

import cg.cmmn.session.SessionUser;

/**
 * AI 품질 현황 (ss01_003_t, 관리자 전용·조회만)
 */
public interface ss01_003_tService {

	/*
	 * 조회 : 프롬프트 버전·모델별 검토 수, 실패율, 평균 시간·토큰, 환각률(인용 미확인), 도움 비율
	 */
	List<Map<String, Object>> selectMain(Map<String, Object> map, SessionUser user);

	/*
	 * 조회 : 평가된 항목 (PYEONGGA_CD 01 도움됨 / 02 틀림, 기본 02). 최대 500건
	 */
	List<Map<String, Object>> selectPyeongga(Map<String, Object> map, SessionUser user);
}
