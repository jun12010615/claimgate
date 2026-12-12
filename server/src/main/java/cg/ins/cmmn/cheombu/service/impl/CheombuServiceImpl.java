package cg.ins.cmmn.cheombu.service.impl;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Resource;

import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import cg.cmmn.exception.BizException;
import cg.cmmn.session.SessionUser;
import cg.cmmn.util.ValueUtil;
import cg.ins.cmmn.InsComDAO;
import cg.ins.cmmn.SagoSangtae;
import cg.ins.cmmn.cheombu.FileStore;
import cg.ins.cmmn.cheombu.FileTypeChecker;
import cg.ins.cmmn.cheombu.service.CheombuService;

/**
 * <pre>
 * @title   사고 첨부 서류
 * @desc    CheombuServiceImpl
 * @package cg.ins.cmmn.cheombu.service.impl
 * </pre>
 *
 * 화면별 규칙
 * <pre>
 *  화면                 보기                                올리기·지우기 (지우기는 올린 본인만)
 *  sg01_001_t 접수·배정  메뉴 권한자 전체 (접수담당·팀장·관리자)  접수담당, 접수·배정(10·20) 상태
 *  ss01_001_t 심사 등록  담당 사정사, 관리자                    담당 사정사, 배정·심사중(20·30) 상태
 *  ss01_002_t 심사 결재  자기 팀 팀장(심사자 팀), 관리자          없음 (결재자는 보기만)
 *  → 결재요청(40) 이후에는 아무도 서류를 바꿀 수 없다: 결재자가 본 증빙이 나중에 바뀌면 안 되기 때문
 * </pre>
 *
 * 업로드 순서 (한 트랜잭션)
 * <pre>
 *  1. 파일 검증 (개수·크기·이름·확장자·시작 바이트) — 하나라도 틀리면 아무것도 저장하지 않음
 *  2. 사고 행 잠금(FOR UPDATE) → 권한·상태·사고당 개수 확인 (결재요청과 동시에 들어와도 한 줄로 처리)
 *  3. 디스크 저장(해시 계산) → DB INSERT
 *  4. DB가 롤백되면 디스크에 쓴 파일도 지운다 (트랜잭션 동기화 afterCompletion) → 고아 파일 방지
 * </pre>
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
@Service("cheombuService")
public class CheombuServiceImpl extends EgovAbstractServiceImpl implements CheombuService {

	private static final Logger LOG = LoggerFactory.getLogger(CheombuServiceImpl.class);

	static final String PGM_SG01 = "sg01_001_t";
	static final String PGM_SS01 = "ss01_001_t";
	static final String PGM_SS02 = "ss01_002_t";

	private static final int MAX_NM_BYTES = 300;

	@Value("${file.max.mb:10}")
	private int maxMb;

	@Value("${file.max.per.request:5}")
	private int maxPerRequest;

	@Value("${file.max.per.sago:20}")
	private int maxPerSago;

	@Resource(name = "cheombuDAO")
	private CheombuDAO dao;

	@Resource(name = "insComDAO")
	private InsComDAO insComDAO;

	@Resource(name = "cheombuFileStore")
	private FileStore store;

	/* ------------------------------------------------------------------ 조회 */

	@Override
	public Map<String, Object> selectCheombu(String pgmId, Map<String, Object> p, SessionUser user) {
		Map<String, Object> sago = loadViewable(pgmId, p, user);
		return result(p, canUpload(pgmId, user, sago));
	}

	/* ------------------------------------------------------------------ 업로드 */

	@Override
	public Map<String, Object> saveCheombu(String pgmId, Map<String, Object> p, List<MultipartFile> files, SessionUser user) {
		String sagoNo = sagoNo(p);

		// 1. 파일 검증 (저장 전에 전부)
		if (files == null || files.isEmpty()) {
			throw new BizException("[" + sagoNo + "] 첨부할 파일을 선택하세요.");
		}
		if (files.size() > maxPerRequest) {
			throw new BizException("[" + sagoNo + "] 한 번에 " + maxPerRequest + "개까지 올릴 수 있습니다.");
		}
		Object seoryu = p.get("SEORYU_CD");
		if (ValueUtil.isBlank(seoryu) || !insComDAO.isValidCode("SG040", seoryu)) {
			throw new BizException("[" + sagoNo + "] 서류 구분을 선택하세요.");
		}
		List<Map<String, Object>> rows = new ArrayList<>();
		for (MultipartFile f : files) {
			rows.add(validate(sagoNo, f));
		}

		// 2. 잠금 → 권한·상태·개수
		if (dao.selectSagoForUpdate(p) == null) {
			throw new BizException("[" + sagoNo + "] 대상이 없거나 권한이 없습니다.");
		}
		Map<String, Object> sago = loadViewable(pgmId, p, user);
		requireUpload(pgmId, user, sago, sagoNo);
		if (dao.selectCnt(p) + files.size() > maxPerSago) {
			throw new BizException("[" + sagoNo + "] 사고 1건에 서류는 " + maxPerSago + "개까지 첨부할 수 있습니다.");
		}

		// 3. 저장 + 4. 롤백되면 파일 정리
		List<String> saved = new ArrayList<>();
		cleanUpOnRollback(saved);
		for (int i = 0; i < files.size(); i++) {
			FileStore.Stored s;
			try (InputStream in = files.get(i).getInputStream()) {
				s = store.save(in);
			} catch (IOException e) {
				throw new UncheckedIOException("첨부 파일 저장 실패", e);
			}
			saved.add(s.savePath());

			Map<String, Object> row = rows.get(i);
			row.put("CHEOMBU_NO", dao.selectNewNo());
			row.put("SAGO_NO", sagoNo);
			row.put("SEORYU_CD", seoryu);
			row.put("FILE_SIZE", s.size());
			row.put("SAVE_PATH", s.savePath());
			row.put("FILE_HASH", s.hash());
			row.put("INS_PGM", pgmId);
			row.put("session", p.get("session"));
			dao.insertCheombu(row);
		}
		LOG.info("[첨부] {} {}건 업로드 by {}", sagoNo, files.size(), user.userNo());
		return result(p, true);
	}

	/** 파일 1개 검증 → INSERT할 행 (이름·확장자) */
	private Map<String, Object> validate(String sagoNo, MultipartFile f) {
		String nm = cleanName(f.getOriginalFilename());
		if (nm.isEmpty()) {
			throw new BizException("[" + sagoNo + "] 파일 이름이 없습니다.");
		}
		if (nm.getBytes(StandardCharsets.UTF_8).length > MAX_NM_BYTES) {
			throw new BizException("[" + sagoNo + "] 파일 이름이 너무 깁니다. (한글 약 100자) " + nm);
		}
		String ext = FileTypeChecker.extension(nm);
		if (!FileTypeChecker.isAllowed(ext)) {
			throw new BizException("[" + sagoNo + "] 올릴 수 없는 파일 형식입니다: " + nm + " (허용: " + FileTypeChecker.allowedText() + ")");
		}
		if (f.getSize() <= 0) {
			throw new BizException("[" + sagoNo + "] 빈 파일입니다: " + nm);
		}
		if (f.getSize() > maxMb * 1024L * 1024L) {
			throw new BizException("[" + sagoNo + "] 파일 1개는 " + maxMb + "MB까지 올릴 수 있습니다: " + nm);
		}
		if (!FileTypeChecker.matches(ext, header(f))) {
			throw new BizException("[" + sagoNo + "] 파일 내용이 확장자(." + ext + ")와 맞지 않습니다: " + nm);
		}
		Map<String, Object> row = new HashMap<>();
		row.put("FILE_NM", nm);
		row.put("FILE_EXT", ext);
		return row;
	}

	/** 브라우저에 따라 경로가 붙어 오는 이름 → 마지막 부분만, 제어문자 제거 */
	static String cleanName(String original) {
		if (original == null) {
			return "";
		}
		String nm = original.replace('\\', '/');
		nm = nm.substring(nm.lastIndexOf('/') + 1);
		return nm.replaceAll("\\p{Cntrl}", "").trim();
	}

	private static byte[] header(MultipartFile f) {
		try (InputStream in = f.getInputStream()) {
			return in.readNBytes(FileTypeChecker.HEADER_LEN);
		} catch (IOException e) {
			throw new UncheckedIOException("첨부 파일 읽기 실패", e);
		}
	}

	/** 트랜잭션이 커밋되지 않으면(롤백·예외) 이번 요청에서 디스크에 쓴 파일을 지운다 */
	private void cleanUpOnRollback(List<String> saved) {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status != STATUS_COMMITTED) {
					saved.forEach(store::deleteQuietly);
					LOG.info("[첨부] 롤백으로 저장 파일 {}건 정리", saved.size());
				}
			}
		});
	}

	/* ------------------------------------------------------------------ 삭제 */

	@Override
	public Map<String, Object> deleteCheombu(String pgmId, Map<String, Object> p, SessionUser user) {
		String sagoNo = sagoNo(p);
		number(p, "CHEOMBU_NO", "첨부번호");
		if (dao.selectSagoForUpdate(p) == null) {
			throw new BizException("[" + sagoNo + "] 대상이 없거나 권한이 없습니다.");
		}
		Map<String, Object> sago = loadViewable(pgmId, p, user);
		requireUpload(pgmId, user, sago, sagoNo);

		// 파일은 지우지 않고 표시만 (증빙 보존·감사). 올린 본인 것만
		if (dao.updateDel(p) != 1) {
			throw new BizException("[" + sagoNo + "] 지울 수 있는 서류가 아닙니다. (본인이 올린 서류만 지울 수 있습니다)");
		}
		return result(p, true);
	}

	/* ------------------------------------------------------------------ 다운로드 */

	@Override
	public Download downloadCheombu(String pgmId, Map<String, Object> p, SessionUser user) {
		String sagoNo = sagoNo(p);
		number(p, "CHEOMBU_NO", "첨부번호");
		loadViewable(pgmId, p, user);
		Map<String, Object> f = dao.selectFile(p);
		if (f == null) {
			throw new BizException("[" + sagoNo + "] 서류가 없거나 삭제되었습니다.");
		}
		Path path = store.resolve((String) f.get("SAVE_PATH"));
		try {
			if (!Files.isRegularFile(path) || !store.hash(path).equals(f.get("FILE_HASH"))) {
				LOG.error("[첨부] 파일 없음 또는 해시 불일치 (손상·변조 의심): sago={}, no={}", sagoNo, f.get("CHEOMBU_NO"));
				throw new BizException("[" + sagoNo + "] 서류 파일이 손상되었습니다. 관리자에게 문의하세요.");
			}
			return new Download(path, (String) f.get("FILE_NM"), Files.size(path));
		} catch (IOException e) {
			throw new UncheckedIOException("첨부 파일 읽기 실패", e);
		}
	}

	/* ------------------------------------------------------------------ 권한 */

	/** 사고 + 이 화면에서 볼 수 있는지 (없거나 못 보면 같은 메시지) */
	private Map<String, Object> loadViewable(String pgmId, Map<String, Object> p, SessionUser user) {
		String sagoNo = sagoNo(p);
		Map<String, Object> sago = dao.selectSago(p);
		if (user == null || sago == null || !canView(pgmId, user, sago)) {
			throw new BizException("[" + sagoNo + "] 대상이 없거나 권한이 없습니다.");
		}
		return sago;
	}

	static boolean canView(String pgmId, SessionUser user, Map<String, Object> sago) {
		if (user.hasGwonhan(SessionUser.GWONHAN_ADMIN)) {
			return true;
		}
		switch (pgmId) {
			case PGM_SG01:
				return user.hasGwonhan(SessionUser.GWONHAN_JEOPSU, SessionUser.GWONHAN_TEAMJANG);
			case PGM_SS01:
				return user.hasGwonhan(SessionUser.GWONHAN_SAJEONGSA) && user.userNo().equals(sago.get("DAMDANG_NO"));
			case PGM_SS02:
				return user.hasGwonhan(SessionUser.GWONHAN_TEAMJANG) && sago.get("SIMSA_TEAM_CD") != null
						&& ValueUtil.sameValue(user.teamCd(), sago.get("SIMSA_TEAM_CD"));
			default:
				return false;
		}
	}

	static boolean canUpload(String pgmId, SessionUser user, Map<String, Object> sago) {
		SagoSangtae st = SagoSangtae.of((String) sago.get("SANGTAE_CD"));
		switch (pgmId) {
			case PGM_SG01:
				return user.hasGwonhan(SessionUser.GWONHAN_JEOPSU)
						&& (st == SagoSangtae.JEOPSU || st == SagoSangtae.BAEJEONG);
			case PGM_SS01:
				return user.hasGwonhan(SessionUser.GWONHAN_SAJEONGSA) && user.userNo().equals(sago.get("DAMDANG_NO"))
						&& (st == SagoSangtae.BAEJEONG || st == SagoSangtae.SIMSA);
			default:
				return false;
		}
	}

	private static void requireUpload(String pgmId, SessionUser user, Map<String, Object> sago, String sagoNo) {
		if (!canUpload(pgmId, user, sago)) {
			SagoSangtae st = SagoSangtae.of((String) sago.get("SANGTAE_CD"));
			throw new BizException("[" + sagoNo + "] 지금은 서류를 올리거나 지울 수 없습니다. (현재: " + st.getNm()
					+ ", 결재요청 이후에는 서류를 바꿀 수 없습니다)");
		}
	}

	/* ------------------------------------------------------------------ 공통 */

	private Map<String, Object> result(Map<String, Object> p, boolean canUpload) {
		Map<String, Object> res = new HashMap<>();
		res.put("LIST", dao.selectList(p));
		res.put("CAN_UPLOAD_YN", canUpload ? "Y" : "N");
		return res;
	}

	private static String sagoNo(Map<String, Object> p) {
		Object v = p.get("SAGO_NO");
		if (ValueUtil.isBlank(v)) {
			throw new BizException("사고번호 은(는) 필수입력항목입니다.");
		}
		p.put("SAGO_NO", v.toString().trim());
		return v.toString().trim();
	}

	private static void number(Map<String, Object> p, String key, String nm) {
		Object v = p.get(key);
		if (ValueUtil.isBlank(v)) {
			throw new BizException(nm + " 은(는) 필수입력항목입니다.");
		}
		try {
			p.put(key, new BigDecimal(v.toString().trim()).longValueExact());
		} catch (ArithmeticException | NumberFormatException e) {
			throw new BizException(nm + " 형식이 올바르지 않습니다.");
		}
	}
}
