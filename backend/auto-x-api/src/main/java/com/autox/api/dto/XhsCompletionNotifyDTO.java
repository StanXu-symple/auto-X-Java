package com.autox.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 小红书执行器任务完成后向主后端发送完成回调的通知 DTO
 * 注意：主后端接收此通知后仅以 jobId 从 PostgreSQL browser_job_results 表读取权威结果，防止请求体伪造
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class XhsCompletionNotifyDTO {

    private String jobId;

    private String workerId;
}
