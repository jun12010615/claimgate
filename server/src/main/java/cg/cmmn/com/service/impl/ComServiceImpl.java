package cg.cmmn.com.service.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import javax.annotation.Resource;

import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactory;
import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.stereotype.Service;

import cg.cmmn.com.service.ComService;
import cg.cmmn.exception.BizException;

/**
 * <pre>
 * @title   공통 조회
 * @desc    ComServiceImpl
 * </pre>
 *
 * SQL_ID 공통 조회의 위험과 방어
 * <ul>
 *   <li>클라이언트가 실행할 쿼리 ID를 정하는 구조라, 검증이 없으면 아무 쿼리나 실행된다
 *       (예: LoginMapper.selectUser → 비밀번호 해시 유출, xxxMapper.updateMain → 권한 검증 우회)</li>
 *   <li>방어: ① 형식 검사 ② 허용 네임스페이스(PopMapper)만 ③ 실제 존재하는 SELECT 문만</li>
 *   <li>허용 쿼리는 조회 범위를 세션 값으로 제한하도록 작성 (PopMapper.xml 주석 참고)</li>
 * </ul>
 */
@Service("comService")
public class ComServiceImpl extends EgovAbstractServiceImpl implements ComService {

	/** 공통 조회로 호출 가능한 네임스페이스 */
	private static final Set<String> ALLOWED_NAMESPACES = Set.of("PopMapper");

	private static final Pattern SQL_ID   = Pattern.compile("^[A-Za-z]+Mapper\\.[A-Za-z0-9_]+$");
	private static final Pattern GROUP_CD = Pattern.compile("^[A-Z]{2}[0-9]{3}$");
	private static final int MAX_GROUPS = 20;

	@Resource(name = "comDAO")
	private ComDAO comDAO;

	@Resource(name = "sqlSession")
	private SqlSessionFactory sqlSessionFactory;

	@Override
	public List<Map<String, Object>> selectComCode(String groupCds) {
		List<String> groups = new ArrayList<>();
		if (groupCds != null) {
			for (String g : groupCds.split(",")) {
				String t = g.trim();
				if (t.isEmpty()) {
					continue;
				}
				if (!GROUP_CD.matcher(t).matches()) {
					throw new BizException("공통코드 그룹이 올바르지 않습니다.");
				}
				groups.add(t);
			}
		}
		if (groups.isEmpty() || groups.size() > MAX_GROUPS) {
			throw new BizException("공통코드 그룹은 1~" + MAX_GROUPS + "개까지 조회할 수 있습니다.");
		}
		Map<String, Object> p = new HashMap<>();
		p.put("GROUP_LIST", groups);
		return comDAO.selectComCode(p);
	}

	@Override
	public List<Map<String, Object>> selectList(Map<String, Object> map) {
		String sqlId = String.valueOf(map.get("SQL_ID"));
		checkSqlId(sqlId);
		return comDAO.selectList(sqlId, map);
	}

	/** 허용되지 않은 SQL_ID면 업무 예외. 어떤 검사에서 걸렸는지는 사용자에게 알려주지 않는다 */
	void checkSqlId(String sqlId) {
		boolean ok = SQL_ID.matcher(sqlId).matches()
				&& ALLOWED_NAMESPACES.contains(sqlId.substring(0, sqlId.indexOf('.')));
		if (ok) {
			Configuration conf = sqlSessionFactory.getConfiguration();
			ok = conf.hasStatement(sqlId, false);
			if (ok) {
				MappedStatement ms = conf.getMappedStatement(sqlId, false);
				ok = ms.getSqlCommandType() == SqlCommandType.SELECT;
			}
		}
		if (!ok) {
			egovLogger.warn("허용되지 않은 SQL_ID 호출 차단: {}", sqlId);
			throw new BizException("허용되지 않은 조회입니다.");
		}
	}
}
