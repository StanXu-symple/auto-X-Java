package com.autox.skill.components;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * GitHub 公开仓库 SKILL.md 远程拉取与解析组件接口（面向接口编程）
 */
public interface GithubSkillFetcher {

    /**
     * 拉取并解析指定 GitHub 仓库或子路径下的全部 SKILL.md 包
     */
    FetchedRepoSkills fetchSkillsFromGithub(String rawUrl, String explicitRef, String explicitPath);

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class FetchedRepoSkills {
        private String repository;
        private String resolvedRef;
        private String commitSha;
        private String importPath;
        private List<ParsedSkillBundle> bundles;
        private List<String> warnings;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class ParsedSkillBundle {
        private String name;
        private String description;
        private String compiledInstructions;
        private String relativeSkillMdPath;
        private String bundleId;
        private String promptSha256;
        private int fileCount;
        private List<String> referenceFiles;
        private String webUrl;
    }
}
