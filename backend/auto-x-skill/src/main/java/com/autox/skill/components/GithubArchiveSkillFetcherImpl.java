package com.autox.skill.components;

import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.common.config.AutoXSecurityProperties;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.skill.constant.SkillConstants;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 基于 GitHub REST API 与 ZIP 源码归档流的无外部依赖 Skill 导入器实现类
 *
 * 核心解析步骤：
 * 1. 支持解析 https://github.com/{owner}/{repo} 及 /tree/{ref}/{subpath}、/blob/{ref}/{subpath} 等常见地址；
 * 2. 先查询 GitHub API 锁定目标分支的 40 位精确 Commit SHA，确保溯源与版本更新可重复验证；
 * 3. 流式解压 codeload ZIP 归档，定位所有 SKILL.md，提取 YAML Frontmatter（name、description）
 *    并自动合并同级目录下的参考 Markdown 文档，将原文件持久化至本地 skill-bundles 目录。
 */
@Component
public class GithubArchiveSkillFetcherImpl implements GithubSkillFetcher {

    private static final Pattern GITHUB_URL_PATTERN =
            Pattern.compile("^https?://github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)(?:/(tree|blob)/([^/]+)(?:/(.*))?)?/?$");

    private final JsonComponent jsonComponent;
    private final CredentialCipherComponent cipherComponent;
    private final AutoXSecurityProperties securityProperties;
    private final HttpClient httpClient;

    public GithubArchiveSkillFetcherImpl(JsonComponent jsonComponent,
                                         CredentialCipherComponent cipherComponent,
                                         AutoXSecurityProperties securityProperties) {
        this.jsonComponent = jsonComponent;
        this.cipherComponent = cipherComponent;
        this.securityProperties = securityProperties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public FetchedRepoSkills fetchSkillsFromGithub(String rawUrl, String explicitRef, String explicitPath) {
        String cleanUrl = rawUrl == null ? "" : rawUrl.trim().replaceAll("\\.git$", "");
        Matcher matcher = GITHUB_URL_PATTERN.matcher(cleanUrl);
        if (!matcher.matches()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "请输入有效的 GitHub 公开仓库或目录 HTTPS 地址");
        }
        String owner = matcher.group(1);
        String repo = matcher.group(2);
        String urlRef = matcher.group(4);
        String urlSubPath = matcher.group(5);

        String targetRef = explicitRef != null && !explicitRef.isBlank()
                ? explicitRef.trim()
                : (urlRef != null && !urlRef.isBlank() ? urlRef.trim() : resolveDefaultBranch(owner, repo));
        String targetPath = explicitPath != null && !explicitPath.isBlank()
                ? normalizeRelPath(explicitPath)
                : normalizeRelPath(urlSubPath);
        if (targetPath.endsWith("/" + SkillConstants.SKILL_MARKDOWN_FILENAME)) {
            targetPath = targetPath.substring(0, targetPath.length() - SkillConstants.SKILL_MARKDOWN_FILENAME.length() - 1);
        } else if (SkillConstants.SKILL_MARKDOWN_FILENAME.equalsIgnoreCase(targetPath)) {
            targetPath = "";
        }

        String commitSha = resolveCommitSha(owner, repo, targetRef);
        byte[] zipBytes = downloadArchiveZip(owner, repo, commitSha);

        Map<String, String> textFilesByRelPath = extractMarkdownFilesFromZip(zipBytes);
        List<String> warnings = new ArrayList<>();
        List<ParsedSkillBundle> bundles = new ArrayList<>();

        for (Map.Entry<String, String> entry : textFilesByRelPath.entrySet()) {
            String relPath = entry.getKey();
            String fileName = relPath.contains("/") ? relPath.substring(relPath.lastIndexOf('/') + 1) : relPath;
            if (!SkillConstants.SKILL_MARKDOWN_FILENAME.equalsIgnoreCase(fileName)) {
                continue;
            }
            if (!targetPath.isEmpty() && !relPath.equals(targetPath) && !relPath.startsWith(targetPath + "/")) {
                continue;
            }

            String skillDir = relPath.contains("/") ? relPath.substring(0, relPath.lastIndexOf('/')) : "";
            List<String> refFiles = new ArrayList<>();
            StringBuilder referenceAppendix = new StringBuilder();

            for (Map.Entry<String, String> candidate : textFilesByRelPath.entrySet()) {
                String candPath = candidate.getKey();
                if (candPath.equals(relPath)) {
                    continue;
                }
                boolean insideSkillDir = skillDir.isEmpty()
                        ? !candPath.contains("/")
                        : candPath.startsWith(skillDir + "/");
                if (insideSkillDir && candPath.toLowerCase().endsWith(".md")) {
                    String shortRefName = skillDir.isEmpty() ? candPath : candPath.substring(skillDir.length() + 1);
                    refFiles.add(shortRefName);
                    referenceAppendix.append("\n\n---\n### 参考文档: ")
                            .append(shortRefName)
                            .append("\n")
                            .append(candidate.getValue());
                }
            }

            FrontmatterResult fm = parseFrontmatter(entry.getValue(), skillDir, repo);
            String compiled = (fm.body() + referenceAppendix).trim();
            if (compiled.isEmpty()) {
                warnings.add("跳过内容为空的 SKILL.md: " + relPath);
                continue;
            }

            String bundleId = UUID.randomUUID().toString().replace("-", "");
            persistBundleToDisk(bundleId, relPath, entry.getValue());

            bundles.add(ParsedSkillBundle.builder()
                    .name(fm.name())
                    .description(fm.description())
                    .compiledInstructions(compiled)
                    .relativeSkillMdPath(relPath)
                    .bundleId(bundleId)
                    .promptSha256(cipherComponent.sha256Hex(compiled))
                    .fileCount(1 + refFiles.size())
                    .referenceFiles(refFiles)
                    .webUrl("https://github.com/" + owner + "/" + repo + "/blob/" + commitSha + "/" + relPath)
                    .build());
        }

        if (bundles.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "在目标 GitHub 仓库或路径下未找到有效的 SKILL.md 文件");
        }

        return FetchedRepoSkills.builder()
                .repository(owner + "/" + repo)
                .resolvedRef(targetRef)
                .commitSha(commitSha)
                .importPath(targetPath)
                .bundles(bundles)
                .warnings(warnings)
                .build();
    }

    private String resolveDefaultBranch(String owner, String repo) {
        URI uri = URI.create(SkillConstants.GITHUB_API_BASE + "/repos/" + owner + "/" + repo);
        JsonNode node = sendGithubJsonGet(uri);
        return node != null && node.hasNonNull("default_branch") ? node.get("default_branch").asText() : "main";
    }

    private String resolveCommitSha(String owner, String repo, String ref) {
        URI uri = URI.create(SkillConstants.GITHUB_API_BASE + "/repos/" + owner + "/" + repo + "/commits/" + ref);
        JsonNode node = sendGithubJsonGet(uri);
        if (node == null || !node.hasNonNull("sha")) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "无法解析 GitHub 分支或 Commit: " + ref);
        }
        return node.get("sha").asText();
    }

    private JsonNode sendGithubJsonGet(URI uri) {
        try {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "Auto-X-Java-Skill-Importer")
                    .timeout(Duration.ofSeconds(30))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) {
                throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "GitHub 仓库或目标分支不存在（仅支持公开仓库）");
            }
            if (response.statusCode() != 200) {
                throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "请求 GitHub API 失败: HTTP " + response.statusCode());
            }
            return jsonComponent.fromJson(response.body(), JsonNode.class);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "连接 GitHub API 网络失败: " + ex.getMessage());
        }
    }

    private byte[] downloadArchiveZip(String owner, String repo, String commitSha) {
        String url = String.format(SkillConstants.GITHUB_CODELOAD_ZIP_TEMPLATE, owner, repo, commitSha);
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .header("User-Agent", "Auto-X-Java-Skill-Importer")
                    .timeout(Duration.ofSeconds(90))
                    .GET()
                    .build();
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200 || response.body() == null) {
                throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "下载 GitHub 仓库压缩包失败: HTTP " + response.statusCode());
            }
            return response.body();
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "下载 GitHub 归档网络异常: " + ex.getMessage());
        }
    }

    private Map<String, String> extractMarkdownFilesFromZip(byte[] zipBytes) {
        Map<String, String> files = new LinkedHashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String entryName = entry.getName();
                int slashIdx = entryName.indexOf('/');
                if (slashIdx < 0 || slashIdx + 1 >= entryName.length()) {
                    continue;
                }
                String relPath = entryName.substring(slashIdx + 1);
                if (relPath.toLowerCase().endsWith(".md") && entry.getSize() < 512_000) {
                    byte[] contentBytes = zis.readAllBytes();
                    if (contentBytes.length <= 512_000) {
                        files.put(relPath, new String(contentBytes, StandardCharsets.UTF_8));
                    }
                }
            }
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "解析 GitHub 仓库 ZIP 归档失败");
        }
        return files;
    }

    private record FrontmatterResult(String name, String description, String body) {
    }

    private FrontmatterResult parseFrontmatter(String markdown, String skillDir, String repoName) {
        String trimmed = markdown.trim();
        String fallbackName = !skillDir.isEmpty()
                ? (skillDir.contains("/") ? skillDir.substring(skillDir.lastIndexOf('/') + 1) : skillDir)
                : repoName;
        String parsedName = null;
        String parsedDesc = null;
        String body = trimmed;

        if (trimmed.startsWith("---")) {
            int secondDash = trimmed.indexOf("\n---", 3);
            if (secondDash > 0) {
                String yamlHeader = trimmed.substring(3, secondDash).trim();
                body = trimmed.substring(secondDash + 4).trim();
                for (String line : yamlHeader.split("\r?\n")) {
                    int colon = line.indexOf(':');
                    if (colon > 0) {
                        String key = line.substring(0, colon).trim();
                        String val = line.substring(colon + 1).trim().replaceAll("^[\"']|[\"']$", "");
                        if ("name".equalsIgnoreCase(key) && !val.isEmpty()) {
                            parsedName = val;
                        } else if ("description".equalsIgnoreCase(key) && !val.isEmpty()) {
                            parsedDesc = val;
                        }
                    }
                }
            }
        }
        String finalName = parsedName != null ? parsedName : fallbackName;
        if (finalName.length() > 95) {
            finalName = finalName.substring(0, 95);
        }
        return new FrontmatterResult(finalName, parsedDesc, body);
    }

    private void persistBundleToDisk(String bundleId, String relPath, String rawContent) {
        try {
            Path target = Paths.get(
                    securityProperties.getStorageRootDir(),
                    SkillConstants.SKILL_BUNDLE_SUB_DIR,
                    bundleId,
                    SkillConstants.SKILL_MARKDOWN_FILENAME
            ).toAbsolutePath().normalize();
            Files.createDirectories(target.getParent());
            Files.writeString(target, rawContent, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    private String normalizeRelPath(String path) {
        if (path == null) {
            return "";
        }
        return path.trim().replaceAll("^/+|/+$", "");
    }
}
