package cg.ins.sg.sg01.service;

import java.util.List;
import java.util.Map;

import cg.cmmn.session.SessionUser;

/**
 * 사고 접수·배정 (sg01_001_t)
 */
public interface sg01_001_tService {

	/*
	 * 조회 : 사고 목록
	 */
	List<Map<String, Object>> selectMain(Map<String, Object> map);

	/*
	 * 저장 (INSERT: 접수 / UPDATE: 내용수정·배정 / DELETE: 접수취소) — 한 트랜잭션
	 */
	void saveMain(List<Map<String, Object>> dsMain, SessionUser user);
}
