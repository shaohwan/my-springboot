package com.demo.daniel.service;

import com.demo.daniel.convert.OrgConvert;
import com.demo.daniel.exception.BusinessException;
import com.demo.daniel.model.ErrorCode;
import com.demo.daniel.model.dto.OrgUpsertDTO;
import com.demo.daniel.model.entity.Org;
import com.demo.daniel.model.entity.User;
import com.demo.daniel.model.vo.OrgVO;
import com.demo.daniel.repository.OrgRepository;
import com.demo.daniel.repository.UserRepository;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class OrgService {

    @Autowired
    private OrgRepository orgRepository;
    @Autowired
    private UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<OrgVO> getOrgTree() {
        List<Org> allOrgs = orgRepository.findAll();
        return buildTree(allOrgs, loadLeaderNames(allOrgs));
    }

    @Transactional(readOnly = true)
    public OrgVO getOrg(Long id) {
        Org org = getOrgEntity(id);
        return OrgConvert.convertToVO(org, loadLeaderNames(List.of(org)));
    }

    public Org getOrgEntity(Long id) {
        return orgRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORG_NOT_EXIST.getCode(), "Org ID " + id + " not found"));
    }

    @Transactional
    public void upsertOrg(OrgUpsertDTO request) {
        String name = StringUtils.trimToEmpty(request.getName());
        if (name.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "机构名称不能为空");
        }
        if (request.getId() != null && !orgRepository.existsById(request.getId())) {
            throw new BusinessException(ErrorCode.ORG_NOT_EXIST.getCode(), "Org ID " + request.getId() + " not found");
        }
        if (request.getLeaderId() != null && !userRepository.existsById(request.getLeaderId())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "负责人不存在,请重新选择");
        }

        Org org = Optional.ofNullable(request.getId())
                .flatMap(id -> orgRepository.findById(id))
                .map(r -> OrgConvert.convertToEntity(request, r))
                .orElseGet(() -> OrgConvert.convertToEntity(request, null));
        org.setName(name);

        Org parent = Optional.ofNullable(request.getParentId())
                .map(parentId -> orgRepository.findById(parentId)
                        .orElseThrow(() -> new BusinessException(ErrorCode.ORG_NOT_EXIST.getCode(), "Org ID " + parentId + " not found")))
                .orElse(null);
        // 上级不能是自己或自己的子孙,否则树会成环
        if (parent != null && org.getId() != null) {
            Long selfId = org.getId();
            boolean invalid = parent.getId().equals(selfId) || collectDescendantIds(selfId).contains(parent.getId());
            if (invalid) {
                throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "上级机构不能选择自己或自己的下级机构");
            }
        }
        org.setParent(parent);
        org.setOrderNum(Optional.ofNullable(request.getOrderNum()).orElse(0));

        orgRepository.save(org);
    }

    @Transactional
    public void deleteOrg(Long id) {
        Org org = getOrgEntity(id);
        if (orgRepository.existsByParentId(id)) {
            throw new BusinessException(ErrorCode.ORG_IN_USE.getCode(), "机构 " + org.getName() + " 存在下级机构,请先删除下级机构");
        }
        List<User> members = userRepository.findByOrgId(id);
        if (!members.isEmpty()) {
            throw new BusinessException(ErrorCode.ORG_IN_USE.getCode(), "机构 " + org.getName() + " 下存在 " + members.size() + " 个用户,请先转移用户");
        }
        orgRepository.delete(org);
    }

    // 自身 + 全部子孙机构 ID,供按机构查人时覆盖下级部门
    public Set<Long> getSelfAndDescendantIds(Long id) {
        Set<Long> ids = collectDescendantIds(id);
        ids.add(id);
        return ids;
    }

    // 收集自身以外的所有子孙机构 ID
    private Set<Long> collectDescendantIds(Long id) {
        Set<Long> ids = new HashSet<>();
        Deque<Long> pending = new ArrayDeque<>();
        pending.push(id);
        while (!pending.isEmpty()) {
            Long current = pending.pop();
            orgRepository.findByParentId(current).forEach(child -> {
                if (ids.add(child.getId())) {
                    pending.push(child.getId());
                }
            });
        }
        return ids;
    }

    private Map<Long, String> loadLeaderNames(List<Org> orgs) {
        Set<Long> leaderIds = orgs.stream()
                .map(Org::getLeaderId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (leaderIds.isEmpty()) {
            return new HashMap<>();
        }
        return userRepository.findAllById(leaderIds).stream()
                .collect(Collectors.toMap(User::getId,
                        user -> StringUtils.isNotBlank(user.getRealName()) ? user.getRealName() : user.getUsername()));
    }

    // 先在 VO 上建索引再挂父子,避免修改受管实体的集合触发不必要的 flush
    private List<OrgVO> buildTree(List<Org> orgs, Map<Long, String> leaderNames) {
        Map<Long, OrgVO> orgMap = new HashMap<>();
        for (Org org : orgs) {
            orgMap.put(org.getId(), OrgConvert.convertToVO(org, leaderNames));
        }

        List<OrgVO> rootOrgs = new ArrayList<>();
        for (Org org : orgs) {
            OrgVO vo = orgMap.get(org.getId());
            Org parent = org.getParent();
            Long parentId = parent == null ? null : parent.getId();
            // 父节点不在结果集内或自引用时提到根级,避免节点丢失
            if (parentId == null || parentId.equals(org.getId()) || !orgMap.containsKey(parentId)) {
                rootOrgs.add(vo);
            } else {
                orgMap.get(parentId).getChildren().add(vo);
            }
        }

        sortTree(rootOrgs);
        return rootOrgs;
    }

    private void sortTree(List<OrgVO> orgs) {
        orgs.sort(Comparator.comparing(OrgVO::getOrderNum, Comparator.nullsLast(Comparator.naturalOrder())));
        orgs.forEach(org -> sortTree(org.getChildren()));
    }
}
