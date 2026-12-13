package com.autox.xhsworker.mapper;

import com.autox.xhsworker.entity.BrowserJobResultEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 小红书与浏览器任务持久结果及完成回调 Outbox 数据访问接口（对应表：browser_job_results）
 */
public interface BrowserJobResultMapper extends BaseMapper<BrowserJobResultEntity> {

    /**
     * 按联合主键 {@code (namespace, job_id)} 查询单条任务持久结果
     *
     * @param namespace 结果命名空间（如 xhs）
     * @param jobId     业务幂等任务 ID
     * @return 持久化结果实体，不存在时返回 null
     */
    BrowserJobResultEntity selectByNamespaceAndJobId(@Param("namespace") String namespace,
                                                     @Param("jobId") String jobId);

    /**
     * 幂等抢占写入运行中任务受理记录（联合主键冲突时静默忽略并返回 0）
     *
     * @param entity 任务初始受理实体
     * @return 实际插入行数（1 表示首次受理成功，0 表示该 job_id 已存在）
     */
    int insertRunningIfAbsent(BrowserJobResultEntity entity);

    /**
     * 幂等插入或更新任务结果（JSONB 安全强转，且保护已确认终态不被覆盖）
     *
     * @param entity        待持久化结果实体
     * @param knownStates   不可被迟到超时观察者降级覆盖的明确终态列表（succeeded / failed）
     * @return 受影响行数
     */
    int upsertJobResult(@Param("entity") BrowserJobResultEntity entity,
                        @Param("knownStates") List<String> knownStates);

    /**
     * 将已受理的任务推进至终态并按需初始化待回调时间（不覆盖已落库的明确终态）
     *
     * @param entity      终态更新实体
     * @param knownStates 不可覆盖的明确终态列表（succeeded / failed）
     * @return 受影响行数
     */
    int finishJobResult(@Param("entity") BrowserJobResultEntity entity,
                        @Param("knownStates") List<String> knownStates);

    /**
     * 为当前工作节点正在执行中的任务续期租约
     *
     * @param namespace      命名空间
     * @param jobId          任务 ID
     * @param workerId       当前执行器节点标识
     * @param runningState   运行中状态编码
     * @param leaseExpiresAt 新的租约到期时间（UTC）
     * @param now            当前时间（UTC）
     * @return 受影响行数
     */
    int renewRunningLease(@Param("namespace") String namespace,
                          @Param("jobId") String jobId,
                          @Param("workerId") String workerId,
                          @Param("runningState") String runningState,
                          @Param("leaseExpiresAt") Instant leaseExpiresAt,
                          @Param("now") Instant now);

    /**
     * 查询到期需向主后端投递完成回调的终态任务列表
     *
     * @param namespace      命名空间（xhs）
     * @param terminalStates 终态状态集合（succeeded / failed / uncertain）
     * @param now            当前时间（UTC）
     * @param limit          单批最大扫描条数
     * @return 待投递回调的任务结果列表
     */
    List<BrowserJobResultEntity> selectDueCompletionCallbacks(@Param("namespace") String namespace,
                                                              @Param("terminalStates") List<String> terminalStates,
                                                              @Param("now") Instant now,
                                                              @Param("limit") int limit);

    /**
     * 标记指定任务的完成回调已成功送达主后端
     *
     * @param namespace   命名空间
     * @param jobId       任务 ID
     * @param deliveredAt 送达完成时间（UTC）
     * @return 受影响行数
     */
    int markCallbackDelivered(@Param("namespace") String namespace,
                              @Param("jobId") String jobId,
                              @Param("deliveredAt") Instant deliveredAt);

    /**
     * 记录一次回调投递失败并更新指数退避后的下次回调时间
     *
     * @param namespace      命名空间
     * @param jobId          任务 ID
     * @param nextCallbackAt 下次重试回调时间（UTC）
     * @param updatedAt      当前更新时间（UTC）
     * @return 受影响行数
     */
    int markCallbackRetry(@Param("namespace") String namespace,
                          @Param("jobId") String jobId,
                          @Param("nextCallbackAt") Instant nextCallbackAt,
                          @Param("updatedAt") Instant updatedAt);

    /**
     * 扫描并抢占租约已过期的孤儿运行中任务（用于实例重启后将失去进程归属的发布任务安全收敛至 uncertain）
     *
     * @param namespace       命名空间
     * @param runningState    运行中状态编码
     * @param now             当前时间（UTC）
     * @param nextRecoveryAt  抢占后的下次恢复冷却时间（UTC）
     * @param limit           单轮最大领取条数
     * @return 已抢占恢复窗口的过期运行中任务列表
     */
    List<BrowserJobResultEntity> claimExpiredRunningJobs(@Param("namespace") String namespace,
                                                         @Param("runningState") String runningState,
                                                         @Param("now") Instant now,
                                                         @Param("nextRecoveryAt") Instant nextRecoveryAt,
                                                         @Param("limit") int limit);
}
