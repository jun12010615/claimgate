package cg.ins.cmmn.cheombu.service;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.springframework.web.multipart.MultipartFile;

import cg.cmmn.session.SessionUser;

/**
 * 사고 첨부 서류 (사고 접수·배정 / 심사 등록 / 심사 결재 화면 공통)
 * <p>
 * pgmId = 요청 URL의 화면 ID. 메뉴 권한은 AuthInterceptor가 URL로 확인하고,
 * "그 화면에서 어느 사고의 서류를 보고·올리고·지울 수 있는지"는 여기서 화면별 규칙으로 정한다.
 */
public interface CheombuService {

	/** 첨부 목록. 반환: { LIST: 목록, CAN_UPLOAD_YN: 이 사용자가 지금 올릴 수 있는지 } */
	Map<String, Object> selectCheombu(String pgmId, Map<String, Object> map, SessionUser user);

	/** 업로드 (SAGO_NO, SEORYU_CD + 파일 1~N개). 반환은 selectCheombu와 같음 */
	Map<String, Object> saveCheombu(String pgmId, Map<String, Object> map, List<MultipartFile> files, SessionUser user);

	/** 삭제 표시 (올린 본인, 결재요청 전까지). 반환은 selectCheombu와 같음 */
	Map<String, Object> deleteCheombu(String pgmId, Map<String, Object> map, SessionUser user);

	/** 다운로드할 파일 (권한·존재·무결성 확인 후) */
	Download downloadCheombu(String pgmId, Map<String, Object> map, SessionUser user);

	/** 다운로드 대상: 실제 경로 + 내려줄 이름 */
	record Download(Path path, String fileNm, long size) {
	}
}
