package cg.cmmn.com.service;

import java.util.List;
import java.util.Map;

/**
 * 공통 조회 (공통코드, 검색 팝업용 단일 조회)
 */
public interface ComService {

	/*
	 * 조회 : 공통코드 여러 그룹 ("SG010,SG020")
	 */
	List<Map<String, Object>> selectComCode(String groupCds);

	/*
	 * 조회 : SQL_ID로 단일 리스트 (허용된 네임스페이스의 SELECT만)
	 */
	List<Map<String, Object>> selectList(Map<String, Object> map);
}
