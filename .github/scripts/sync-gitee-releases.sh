#!/usr/bin/env bash
# 把 GitHub Releases（标题、更新说明、预发布标记与全部附件，如 APK）同步到 Gitee 发行版。
#
# 需要环境变量：
#   GITEE_TOKEN        Gitee 私人令牌（至少勾选 projects 仓库读写权限）
#   GH_TOKEN           GitHub token（Actions 里传 github.token 即可）
#   GITHUB_REPOSITORY  GitHub 仓库，形如 owner/repo（Actions 默认提供）
# 可选：
#   TARGET_TAG         只同步指定 tag；为空且 SYNC_ALL=true 时同步全部历史 Release
#   SYNC_ALL           true / false
#   FORCE_UPLOAD       true 时即使 Gitee 已有同大小附件也删除重传（同版本替换同大小 APK 用）
#   GITEE_OWNER        默认 zengxingyuan7
#   GITEE_REPO         默认 HiSchedule
#   UPLOAD_PARALLEL    附件并发上传数，默认 4

set -euo pipefail

: "${GITEE_TOKEN:?缺少 GITEE_TOKEN：请在 GitHub 仓库 Settings → Secrets and variables → Actions 添加}"
: "${GITHUB_REPOSITORY:?缺少 GITHUB_REPOSITORY}"

GITEE_OWNER="${GITEE_OWNER:-zengxingyuan7}"
GITEE_REPO="${GITEE_REPO:-HiSchedule}"
API="https://gitee.com/api/v5/repos/${GITEE_OWNER}/${GITEE_REPO}"
GITEE_GIT="https://gitee.com/${GITEE_OWNER}/${GITEE_REPO}.git"

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

log() { printf '[sync-gitee] %s\n' "$*" >&2; }

urlencode() {
  jq -rn --arg v "$1" '$v | @uri'
}

api_request() {
  local method="$1" url="$2" payload="${3:-}"
  local resp="$TMP_DIR/api-resp.json"
  local code
  if [[ -n "$payload" ]]; then
    code="$(curl -sS --retry 3 --retry-delay 3 --retry-all-errors --connect-timeout 15 --max-time 120 -o "$resp" -w '%{http_code}' -X "$method" \
      -H 'Content-Type: application/json; charset=utf-8' \
      -H 'Accept: application/json' \
      --data-binary "@$payload" "$url")"
  else
    code="$(curl -sS --retry 3 --retry-delay 3 --retry-all-errors --connect-timeout 15 --max-time 120 -o "$resp" -w '%{http_code}' -X "$method" \
      -H 'Accept: application/json' "$url")"
  fi
  if [[ "$code" -lt 200 || "$code" -ge 300 ]]; then
    log "Gitee API ${method} 失败（HTTP ${code}）"
    cat "$resp" >&2
    printf '\n' >&2
    return 1
  fi
  cat "$resp"
}

wait_for_tag_on_gitee() {
  local tag="$1" i
  for i in $(seq 1 24); do
    if git ls-remote --exit-code --tags "$GITEE_GIT" "refs/tags/${tag}" >/dev/null 2>&1; then
      return 0
    fi
    log "等待 Gitee 镜像同步 tag ${tag}（${i}/24）…"
    sleep 5
  done
  log "Gitee 上仍找不到 tag ${tag}，请确认 Gitee 仓库镜像同步正常"
  return 1
}

find_gitee_release() {
  local tag="$1" page=1 items found=""
  while :; do
    items="$(api_request GET "${API}/releases?access_token=${GITEE_TOKEN}&per_page=100&page=${page}")"
    found="$(jq -r --arg tag "$tag" '[.[] | select(.tag_name == $tag)][0].id // empty' <<<"$items")"
    if [[ -n "$found" ]]; then
      printf '%s' "$found"
      return 0
    fi
    if [[ "$(jq 'length' <<<"$items")" -lt 100 ]]; then
      return 0
    fi
    page=$((page + 1))
  done
}

upsert_gitee_release() {
  local gh_json="$1"
  local tag name body prerelease target existing_id payload_file
  tag="$(jq -r '.tag_name' "$gh_json")"
  name="$(jq -r '.name // .tag_name' "$gh_json")"
  body="$(jq -r '.body // ""' "$gh_json")"
  prerelease="$(jq -r '.prerelease // false' "$gh_json")"
  target="$(jq -r '.target_commitish // "main"' "$gh_json")"
  if [[ -z "$target" || "$target" == "null" ]]; then
    target="main"
  fi

  wait_for_tag_on_gitee "$tag"

  existing_id="$(find_gitee_release "$tag")"
  payload_file="$TMP_DIR/release-payload.json"
  if [[ -n "$existing_id" ]]; then
    jq -n \
      --arg token "$GITEE_TOKEN" \
      --arg tag "$tag" \
      --arg name "$name" \
      --arg body "$body" \
      --argjson prerelease "$prerelease" \
      '{access_token: $token, tag_name: $tag, name: $name, body: $body, prerelease: $prerelease}' \
      >"$payload_file"
    api_request PATCH "${API}/releases/${existing_id}?access_token=${GITEE_TOKEN}" "$payload_file" >"$TMP_DIR/release-resp.json" || return 1
    log "更新 Gitee 发行版 ${tag}（id=${existing_id}）"
  else
    jq -n \
      --arg token "$GITEE_TOKEN" \
      --arg tag "$tag" \
      --arg name "$name" \
      --arg body "$body" \
      --argjson prerelease "$prerelease" \
      --arg target "$target" \
      '{access_token: $token, tag_name: $tag, name: $name, body: $body, prerelease: $prerelease, target_commitish: $target}' \
      >"$payload_file"
    api_request POST "${API}/releases?access_token=${GITEE_TOKEN}" "$payload_file" >"$TMP_DIR/release-resp.json"
    existing_id="$(jq -r '.id // empty' "$TMP_DIR/release-resp.json")"
    log "创建 Gitee 发行版 ${tag}（id=${existing_id}）"
  fi
  if [[ -z "$existing_id" || "$existing_id" == "null" ]]; then
    log "没有拿到 Gitee release id"
    return 1
  fi
  printf '%s' "$existing_id"
}

upload_asset_to_gitee() {
  local release_id="$1" file="$2"
  local filename size existing attach_id attach_size resp code
  filename="$(basename "$file")"
  size="$(wc -c <"$file" | tr -d '[:space:]')"

  existing="$(api_request GET "${API}/releases/${release_id}/attach_files?access_token=${GITEE_TOKEN}&per_page=100")" || return 1
  attach_id="$(jq -r --arg name "$filename" '[.[] | select(.name == $name)][0].id // empty' <<<"$existing")"
  attach_size="$(jq -r --arg name "$filename" '[.[] | select(.name == $name)][0].size // empty' <<<"$existing")"
  if [[ -n "$attach_id" && "$attach_size" == "$size" && "${FORCE_UPLOAD:-false}" != "true" ]]; then
    log "附件已存在且大小一致，跳过：${filename}"
    return 0
  fi
  if [[ -n "$attach_id" ]] && [[ "$attach_size" != "$size" || "${FORCE_UPLOAD:-false}" == "true" ]]; then
    log "${filename} 已存在（Gitee=${attach_size:-未知} 本地=${size}，强制重传=${FORCE_UPLOAD:-false}），先删除旧附件"
    api_request DELETE "${API}/releases/${release_id}/attach_files/${attach_id}?access_token=${GITEE_TOKEN}" >/dev/null
  fi

  log "开始上传附件：${filename}（${size} 字节）"
  resp="$TMP_DIR/upload-resp.json"
  code="$(curl -sS --connect-timeout 15 --max-time 1800 -o "$resp" -w '%{http_code}' -X POST \
    -H 'Accept: application/json' \
    -F "access_token=${GITEE_TOKEN}" \
    -F "file=@${file}" \
    "${API}/releases/${release_id}/attach_files?access_token=${GITEE_TOKEN}")"
  if [[ "$code" -lt 200 || "$code" -ge 300 ]]; then
    log "上传附件 ${filename} 失败（HTTP ${code}）"
    cat "$resp" >&2
    printf '\n' >&2
    return 1
  fi
  log "已上传附件：${filename}"
}

sync_one_release() {
  local tag="$1"
  local gh_json="$TMP_DIR/gh-release.json"
  local asset_dir="$TMP_DIR/assets"
  mkdir -p "$asset_dir"

  log "同步 GitHub Release ${tag}"
  gh api "repos/${GITHUB_REPOSITORY}/releases/tags/$(urlencode "$tag")" >"$gh_json"

  if [[ "$(jq -r '.draft // false' "$gh_json")" == "true" ]]; then
    log "跳过草稿 Release ${tag}"
    return 0
  fi

  local release_id
  release_id="$(upsert_gitee_release "$gh_json")"

  local asset_count
  asset_count="$(jq '.assets | length' "$gh_json")"
  if [[ "$asset_count" -eq 0 ]]; then
    log "Release ${tag} 没有附件"
    return 0
  fi

  # 先对账再下载：Gitee 上已有同大小附件时不重复下载 GitHub 资产，
  # 让每日定时对账保持轻量。
  local existing_json asset_name gh_size gitee_id gitee_size
  existing_json="$(api_request GET "${API}/releases/${release_id}/attach_files?access_token=${GITEE_TOKEN}&per_page=100")" || return 1
  while IFS=$'\t' read -r asset_name gh_size; do
    [[ -z "$asset_name" ]] && continue
    gitee_id="$(jq -r --arg name "$asset_name" '[.[] | select(.name == $name)][0].id // empty' <<<"$existing_json")"
    gitee_size="$(jq -r --arg name "$asset_name" '[.[] | select(.name == $name)][0].size // empty' <<<"$existing_json")"
    if [[ -n "$gitee_id" && "$gitee_size" == "$gh_size" && "${FORCE_UPLOAD:-false}" != "true" ]]; then
      log "附件已存在且大小一致，跳过：${asset_name}"
      continue
    fi
    gh release download "$tag" \
      --repo "$GITHUB_REPOSITORY" \
      --dir "$asset_dir" \
      --pattern "$asset_name" \
      --clobber
    printf '%s\0%s\0' "$release_id" "${asset_dir}/${asset_name}" >>"$UPLOAD_TASKS"
    log "已下载 ${asset_name}，加入上传队列"
  done < <(jq -r '.assets[] | [.name, (.size // 0 | tostring)] | @tsv' "$gh_json")
}

if [[ "${1:-}" == "--upload-asset" ]]; then
  upload_asset_to_gitee "$2" "$3"
  exit 0
fi

UPLOAD_TASKS="$TMP_DIR/upload-tasks.bin"
: >"$UPLOAD_TASKS"

tags=()
if [[ -n "${TARGET_TAG:-}" ]]; then
  tags+=("$TARGET_TAG")
elif [[ "${SYNC_ALL:-false}" == "true" ]]; then
  while IFS= read -r t; do
    [[ -n "$t" ]] && tags+=("$t")
  done < <(
    gh release list \
      --repo "$GITHUB_REPOSITORY" \
      --limit 100 \
      --json tagName,isDraft,publishedAt \
      --jq 'map(select(.isDraft | not)) | sort_by(.publishedAt) | .[].tagName'
  )
else
  log "未指定 TARGET_TAG，也没有开启 SYNC_ALL，没有可同步的内容"
  exit 1
fi

if [[ ${#tags[@]} -eq 0 ]]; then
  log "没有需要同步的正式 Release"
  exit 0
fi

for tag in "${tags[@]}"; do
  sync_one_release "$tag"
done

if [[ -s "$UPLOAD_TASKS" ]]; then
  log "开始上传附件（并发 ${UPLOAD_PARALLEL:-4}）"
  xargs -0 -n 2 -P "${UPLOAD_PARALLEL:-4}" bash "$0" --upload-asset <"$UPLOAD_TASKS"
fi

log "全部完成：共同步 ${#tags[@]} 个 Release"
