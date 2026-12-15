package com.demo.daniel.convert;

import com.demo.daniel.model.dto.OrgUpsertDTO;
import com.demo.daniel.model.entity.Org;
import com.demo.daniel.model.vo.OrgVO;
import org.springframework.beans.BeanUtils;

import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;

public class OrgConvert {

    private OrgConvert() {
    }

    // 只转扁平字段,层级由 OrgService 在 VO 上组装,不去动实体的 children
    public static OrgVO convertToVO(Org org, Map<Long, String> leaderNames) {
        OrgVO orgVO = new OrgVO();
        BeanUtils.copyProperties(org, orgVO, "children");

        orgVO.setParentId(Optional.ofNullable(org.getParent()).map(Org::getId).orElse(null));
        orgVO.setParentName(Optional.ofNullable(org.getParent()).map(Org::getName).orElse(null));
        orgVO.setLeaderName(leaderNames.get(org.getLeaderId()));
        orgVO.setChildren(new ArrayList<>());
        return orgVO;
    }

    public static Org convertToEntity(OrgUpsertDTO dto, Org org) {
        Org newOrg = new Org();
        if (org != null)
            newOrg = org;
        BeanUtils.copyProperties(dto, newOrg);
        return newOrg;
    }
}
