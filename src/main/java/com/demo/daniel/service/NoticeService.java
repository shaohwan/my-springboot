package com.demo.daniel.service;

import com.demo.daniel.convert.AttachmentConvert;
import com.demo.daniel.convert.NoticeConvert;
import com.demo.daniel.exception.BusinessException;
import com.demo.daniel.model.ErrorCode;
import com.demo.daniel.model.dto.NoticeMyQueryDTO;
import com.demo.daniel.model.dto.NoticeQueryDTO;
import com.demo.daniel.model.dto.NoticeUpsertDTO;
import com.demo.daniel.model.entity.*;
import com.demo.daniel.model.vo.NoticeVO;
import com.demo.daniel.repository.*;
import com.demo.daniel.util.NoticeSpecifications;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class NoticeService {

    /**
     * 置顶优先,其次按发布(没发布就按创建)时间倒序
     */
    private static final Sort NOTICE_SORT = Sort.by(Sort.Direction.DESC, "top")
            .and(Sort.by(Sort.Direction.DESC, "publishTime"))
            .and(Sort.by(Sort.Direction.DESC, "createTime"));

    @Autowired
    private NoticeRepository noticeRepository;
    @Autowired
    private NoticeReadRepository noticeReadRepository;
    @Autowired
    private NoticeReceiverRepository noticeReceiverRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private OrgRepository orgRepository;
    @Autowired
    private OrgService orgService;
    @Autowired
    private AttachmentRepository attachmentRepository;

    @Transactional(readOnly = true)
    public Page<NoticeVO> getNotices(NoticeQueryDTO request) {
        Specification<Notice> spec = NoticeSpecifications.buildSpecification(
                request.getTitle(), request.statusEnum());
        return noticeRepository.findAll(spec, PageRequest.of(request.getPage(), request.getSize(), NOTICE_SORT))
                .map(NoticeConvert::convertToVO);
    }

    @Transactional(readOnly = true)
    public NoticeVO getNotice(Long id) {
        return toDetailVO(getEntity(id));
    }

    /**
     * 站内消息看详情,顺便标成已读,普通用户没管理端权限也走这个
     */
    @Transactional
    public NoticeVO getMyNotice(Long id) {
        NoticeVO noticeVO = toDetailVO(getEntity(id));
        markRead(List.of(id));
        noticeVO.setRead(Boolean.TRUE);
        return noticeVO;
    }

    private NoticeVO toDetailVO(Notice notice) {
        NoticeVO noticeVO = NoticeConvert.convertToVO(notice);
        fillReceivers(noticeVO, noticeReceiverRepository.findByNoticeId(notice.getId()));
        fillAttachments(noticeVO, notice.getAttachmentIds());
        return noticeVO;
    }

    @Transactional
    public void upsertNotice(NoticeUpsertDTO request) {
        if (StringUtils.isBlank(request.getTitle())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "公告标题不能为空");
        }

        Notice notice = Optional.ofNullable(request.getId())
                .flatMap(noticeRepository::findById)
                .map(existing -> NoticeConvert.convertToEntity(request, existing))
                .orElseGet(() -> NoticeConvert.convertToEntity(request, null));

        // 草稿转正式发布时补一次发布人和发布时间,之后再编辑不覆盖
        if (notice.getStatus() == NoticeStatus.PUBLISHED && notice.getPublishTime() == null) {
            notice.setPublishTime(LocalDateTime.now());
            notice.setPublisher(currentUsername());
        }

        notice.setAttachmentIds(joinIds(request.getAttachmentIds()));
        Notice saved = noticeRepository.save(notice);

        saveReceivers(saved.getId(), request.getOrgIds(), request.getUserIds());
    }

    /**
     * 接收对象整体覆盖,部门和人都只存 ID
     * 已经被所选部门覆盖的人不再单独存一条,避免同一个人收到两份
     */
    private void saveReceivers(Long noticeId, List<Long> orgIds, List<Long> userIds) {
        noticeReceiverRepository.deleteByNoticeId(noticeId);

        List<Long> orgList = distinct(orgIds);
        List<Long> userList = distinct(userIds);
        if (!orgList.isEmpty()) {
            Set<Long> covered = coveredUserIds(orgList);
            userList = userList.stream().filter(userId -> !covered.contains(userId)).toList();
        }

        List<NoticeReceiver> receivers = new ArrayList<>();
        orgList.forEach(orgId -> receivers.add(NoticeReceiver.ofOrg(noticeId, orgId)));
        userList.forEach(userId -> receivers.add(NoticeReceiver.ofUser(noticeId, userId)));
        noticeReceiverRepository.saveAll(receivers);
    }

    // 所选部门及其下级部门下的人员 ID
    private Set<Long> coveredUserIds(List<Long> orgIds) {
        Set<Long> orgSet = new HashSet<>();
        orgIds.forEach(orgId -> orgSet.addAll(orgService.getSelfAndDescendantIds(orgId)));
        return userRepository.findByOrgIdIn(orgSet).stream().map(User::getId).collect(Collectors.toSet());
    }

    private List<Long> distinct(List<Long> ids) {
        return ids == null ? List.of()
                : ids.stream().filter(Objects::nonNull).distinct().toList();
    }

    @Transactional
    public void deleteNotices(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        List<Notice> notices = noticeRepository.findAllById(ids);
        if (notices.size() != ids.size()) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_EXIST.getCode(), "部分公告不存在,请刷新后重试");
        }
        // 已读和接收记录没建外键关联,删公告时手工清掉
        noticeReadRepository.deleteByNoticeIdIn(ids);
        noticeReceiverRepository.deleteByNoticeIdIn(ids);
        noticeRepository.deleteAll(notices);
    }

    /**
     * 我看得到的公告,带当前用户的已读标记
     */
    @Transactional(readOnly = true)
    public Page<NoticeVO> getMyNotices(NoticeMyQueryDTO request) {
        User user = currentUser();
        Page<Notice> page = noticeRepository.findAll(
                mineSpecification(user, request.getTitle(), request.statusEnum(), request.getRead()),
                PageRequest.of(request.getPage(), request.getSize(), NOTICE_SORT));

        List<Long> ids = page.getContent().stream().map(Notice::getId).toList();
        Set<Long> readIds = ids.isEmpty() ? Collections.emptySet()
                : noticeReadRepository.findByUserIdAndNoticeIdIn(user.getId(), ids).stream()
                .filter(read -> !Boolean.TRUE.equals(read.getDeleted()))
                .map(NoticeRead::getNoticeId).collect(Collectors.toSet());

        return page.map(notice -> {
            NoticeVO noticeVO = NoticeConvert.convertToVO(notice);
            noticeVO.setRead(readIds.contains(notice.getId()));
            return noticeVO;
        });
    }

    @Transactional(readOnly = true)
    public long getUnreadCount() {
        User user = currentUser();
        return noticeRepository.count(mineSpecification(user, null, null, Boolean.FALSE));
    }

    @Transactional
    public void markRead(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        User user = currentUser();
        Set<Long> recorded = noticeReadRepository.findByUserIdAndNoticeIdIn(user.getId(), ids).stream()
                .map(NoticeRead::getNoticeId).collect(Collectors.toSet());
        noticeReadRepository.saveAll(ids.stream()
                .filter(id -> !recorded.contains(id))
                .map(id -> new NoticeRead(id, user.getId(), Boolean.FALSE))
                .toList());
    }

    /**
     * 站内消息里的删除,只对自己生效,顺手标成已读
     */
    @Transactional
    public void dismissMyNotices(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        User user = currentUser();
        List<NoticeRead> exists = noticeReadRepository.findByUserIdAndNoticeIdIn(user.getId(), ids);
        exists.forEach(read -> read.setDeleted(Boolean.TRUE));

        Set<Long> recorded = exists.stream().map(NoticeRead::getNoticeId).collect(Collectors.toSet());
        List<NoticeRead> newRecords = ids.stream()
                .filter(id -> !recorded.contains(id))
                .map(id -> new NoticeRead(id, user.getId(), Boolean.TRUE))
                .toList();
        noticeReadRepository.saveAll(Stream.concat(exists.stream(), newRecords.stream()).toList());
    }

    @Transactional
    public void markAllRead() {
        User user = currentUser();
        List<Notice> unread = noticeRepository.findAll(mineSpecification(user, null, null, Boolean.FALSE));
        noticeReadRepository.saveAll(unread.stream()
                .map(notice -> new NoticeRead(notice.getId(), user.getId(), Boolean.FALSE))
                .toList());
    }

    private Specification<Notice> mineSpecification(User user, String title, NoticeStatus status, Boolean read) {
        return NoticeSpecifications.buildMineSpecification(user.getId(), orgChainIds(user), title, status, read);
    }

    /**
     * 所属机构及其全部上级,公告只要选中其中任一级就能收到
     */
    private Set<Long> orgChainIds(User user) {
        Set<Long> ids = new HashSet<>();
        Org org = user.getOrg();
        // 层级不深,直接顺着 parent 往上走,防环就靠 ids 判重
        while (org != null && ids.add(org.getId())) {
            org = org.getParent();
        }
        return ids;
    }

    private void fillReceivers(NoticeVO noticeVO, List<NoticeReceiver> receivers) {
        List<Long> orgIds = distinctTargetIds(receivers, NoticeReceiver.TYPE_ORG);
        List<Long> userIds = distinctTargetIds(receivers, NoticeReceiver.TYPE_USER);
        noticeVO.setOrgIds(orgIds);
        noticeVO.setUserIds(userIds);

        // findAllById 不保证顺序,按 ID 建索引后再回填名字
        if (!orgIds.isEmpty()) {
            Map<Long, String> names = orgRepository.findAllById(orgIds).stream()
                    .collect(Collectors.toMap(Org::getId, Org::getName));
            noticeVO.setOrgNames(orgIds.stream().map(names::get).toList());
        }
        if (!userIds.isEmpty()) {
            Map<Long, String> names = userRepository.findAllById(userIds).stream()
                    .collect(Collectors.toMap(User::getId,
                            user -> StringUtils.isNotBlank(user.getRealName()) ? user.getRealName() : user.getUsername()));
            noticeVO.setUserNames(userIds.stream().map(names::get).toList());
        }
    }

    private List<Long> distinctTargetIds(List<NoticeReceiver> receivers, int type) {
        return receivers.stream()
                .filter(receiver -> receiver.getType() == type)
                .map(NoticeReceiver::getTargetId)
                .distinct()
                .toList();
    }

    private void fillAttachments(NoticeVO noticeVO, String attachmentIds) {
        if (StringUtils.isBlank(attachmentIds)) {
            noticeVO.setAttachments(Collections.emptyList());
            return;
        }
        List<Long> ids = Arrays.stream(attachmentIds.split(","))
                .filter(StringUtils::isNotBlank)
                .map(Long::valueOf)
                .toList();
        noticeVO.setAttachments(attachmentRepository.findAllById(ids).stream()
                .map(AttachmentConvert::convertToVO).toList());
    }

    private String joinIds(List<Long> ids) {
        return ids == null || ids.isEmpty() ? null : ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private Notice getEntity(Long id) {
        return noticeRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTICE_NOT_EXIST.getCode(), "Notice ID " + id + " not found"));
    }

    private User currentUser() {
        return userRepository.findByUsername(currentUsername())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_EXIST.getCode(), "Current user not found"));
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
