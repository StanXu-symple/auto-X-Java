package com.autox.poller.service;

import com.autox.common.vo.PaginatedVO;
import com.autox.poller.dto.MonitoredUserCreateDTO;
import com.autox.poller.dto.MonitoredUserUpdateDTO;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.enums.PollTriggerEnum;
import com.autox.poller.vo.MonitoredUserVO;

import java.util.List;
import java.util.Map;

/**
 * X 监听账号管理与单账号轮询执行服务接口（面向接口编程）
 */
public interface MonitoredUserService {

    /**
     * 分页查询监听账号
     */
    PaginatedVO<MonitoredUserVO> listUsers(int page, int pageSize, String search, Boolean isActive, Boolean archived);

    /**
     * 查询所有未归档的监听账号实体（供 AI 监听任务和 QQ 通知目标订阅校验使用）
     */
    List<MonitoredUserEntity> listAllActiveOrPausedEntities();

    /**
     * 按 ID 批量查询账号映射
     */
    Map<Integer, MonitoredUserEntity> mapByIds(List<Integer> ids);

    /**
     * 获取单个监听账号
     */
    MonitoredUserVO getUserById(Integer id);

    /**
     * 新增监听账号（若为历史归档账号则重新激活）
     */
    MonitoredUserVO createUser(MonitoredUserCreateDTO request);

    /**
     * 更新监听账号周期及过滤规则
     */
    MonitoredUserVO updateUser(Integer id, MonitoredUserUpdateDTO request);

    /**
     * 暂停监听账号
     */
    MonitoredUserVO pauseUser(Integer id);

    /**
     * 恢复监听账号
     */
    MonitoredUserVO resumeUser(Integer id);

    /**
     * 立即触发一次手动轮询调度
     */
    Map<String, Object> triggerImmediatePoll(Integer id);

    /**
     * 删除监听账号（若已有采集推文则软归档以保护关联文章与审计，否则物理删除）
     */
    String deleteOrArchiveUser(Integer id);

    /**
     * 执行单账号完整增量轮询流程（支持分页断点续传、poll_generation 并发围栏与下游新帖分发）
     */
    void executePollForAccount(MonitoredUserEntity claimedAccount, PollTriggerEnum trigger);
}
