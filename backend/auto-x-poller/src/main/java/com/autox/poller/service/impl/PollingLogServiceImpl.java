package com.autox.poller.service.impl;

import com.autox.common.vo.PaginatedVO;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.entity.PollingLogEntity;
import com.autox.poller.mapper.MonitoredUserMapper;
import com.autox.poller.mapper.PollingLogMapper;
import com.autox.poller.service.PollingLogService;
import com.autox.poller.vo.PollingRunVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 轮询执行记录审计服务实现类
 */
@Service
public class PollingLogServiceImpl implements PollingLogService {

    private final PollingLogMapper pollingLogMapper;
    private final MonitoredUserMapper monitoredUserMapper;

    public PollingLogServiceImpl(PollingLogMapper pollingLogMapper,
                                 MonitoredUserMapper monitoredUserMapper) {
        this.pollingLogMapper = pollingLogMapper;
        this.monitoredUserMapper = monitoredUserMapper;
    }

    @Override
    public PaginatedVO<PollingRunVO> listLogs(int page,
                                              int pageSize,
                                              Integer monitoredUserId,
                                              String status,
                                              String trigger,
                                              Instant startedAfter,
                                              Instant startedBefore) {
        LambdaQueryWrapper<PollingLogEntity> wrapper = new LambdaQueryWrapper<>();
        if (monitoredUserId != null) {
            wrapper.eq(PollingLogEntity::getMonitoredUserId, monitoredUserId);
        }
        if (status != null && !status.isBlank()) {
            wrapper.eq(PollingLogEntity::getStatus, status.trim());
        }
        if (trigger != null && !trigger.isBlank()) {
            wrapper.eq(PollingLogEntity::getTrigger, trigger.trim());
        }
        if (startedAfter != null) {
            wrapper.ge(PollingLogEntity::getStartedAt, startedAfter);
        }
        if (startedBefore != null) {
            wrapper.le(PollingLogEntity::getStartedAt, startedBefore);
        }
        wrapper.orderByDesc(PollingLogEntity::getStartedAt).orderByDesc(PollingLogEntity::getId);

        Page<PollingLogEntity> mpPage = pollingLogMapper.selectPage(new Page<>(page, pageSize), wrapper);
        return PaginatedVO.of(toRunVOs(mpPage.getRecords()), mpPage.getTotal(), page, pageSize);
    }

    @Override
    public List<PollingRunVO> listRecentRuns(int limit) {
        LambdaQueryWrapper<PollingLogEntity> wrapper = new LambdaQueryWrapper<PollingLogEntity>()
                .orderByDesc(PollingLogEntity::getStartedAt)
                .orderByDesc(PollingLogEntity::getId);
        Page<PollingLogEntity> page = pollingLogMapper.selectPage(new Page<>(1, limit), wrapper);
        return toRunVOs(page.getRecords());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteById(Long id) {
        pollingLogMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void clearAll() {
        pollingLogMapper.deleteAllLogs();
    }

    private List<PollingRunVO> toRunVOs(List<PollingLogEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return Collections.emptyList();
        }
        List<Integer> userIds = entities.stream()
                .map(PollingLogEntity::getMonitoredUserId)
                .filter(id -> id != null)
                .distinct()
                .toList();
        Map<Integer, MonitoredUserEntity> userMap = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (MonitoredUserEntity u : monitoredUserMapper.selectBatchIds(userIds)) {
                userMap.put(u.getId(), u);
            }
        }
        return entities.stream().map(e -> {
            MonitoredUserEntity u = userMap.get(e.getMonitoredUserId());
            return PollingRunVO.builder()
                    .id(e.getId())
                    .monitoredUserId(e.getMonitoredUserId())
                    .username(u != null ? u.getUsername() : "")
                    .trigger(e.getTrigger())
                    .status(e.getStatus())
                    .startedAt(e.getStartedAt())
                    .finishedAt(e.getFinishedAt())
                    .durationMs(e.getDurationMs())
                    .tweetsFetched(e.getTweetsFetched())
                    .tweetsInserted(e.getTweetsInserted())
                    .httpStatus(e.getHttpStatus())
                    .errorMessage(e.getErrorMessage())
                    .workerId(e.getWorkerId())
                    .rateLimitResetAt(e.getRateLimitResetAt())
                    .build();
        }).toList();
    }
}
