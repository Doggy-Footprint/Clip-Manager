---
version: 4
run_id: 0d4ae0216fe73383
status: complete
base_commit: 90cb150be30aa10e2f1d218ec01d2e98d18a4c7d
max_verifier_invocations: 2
handoff: none
---

# User Intent
| id | stakeholder | intention | observable goal |
| --- | --- | --- | --- |
| I1 | 사용자 | 리스트 뷰에서도 썸네일로 파일을 식별 | BrowserScreen 리스트 행에 영상/이미지 썸네일, 실패 시 기존 아이콘 |
| I2 | 사용자 | 영상 용량 확인 | 영상 뷰어 제목 오른쪽 MB/GB 스티커 |
| I3 | 사용자 | seekbar 클릭 이동 후 이전 위치로 복귀/재전진 | 뒤로/앞으로 버튼, 클릭 이동만 기록, 각 5개 |
| I4 | 사용자 | 영상 좋아요·시간 북마크 (이후 미디어 무관 모아보기) | 상단 Edit 왼쪽 [북마크][좋아요], 콘텐츠 해시 키로 영속 |
| I5 | 사용자 | 파일 내용이 바뀌거나 앱 내에서 이동해도 메타데이터 유지 | 핑거프린트 자동 갱신 및 메타데이터 rekey |
| I7 | 사용자 | 편집 결과물도 원본의 좋아요·북마크 유지 | 편집 완료 시 결과 파일 fp에 좋아요 복사, 북마크는 컷·속도 반영 위치로 복사 |
| I6 | 사용자 | 다른 미디어로 확장 가능한 구조 | 미디어 무관 저장소/SeekHistory/ViewerTopBar |

# Scope
In scope: ContentFingerprint, FileIdentity 캐시와 자동 갱신(rekey), Favorite/Bookmark Room 테이블 + v1→v2 마이그레이션, MediaMetadataRepository, SeekHistory, 탭/드래그 판정, SizeBadge 포맷, 영상 뷰어 상단바(배지·북마크·좋아요)와 하단 뒤로/앞으로 버튼, seekbar 북마크 마커, 북마크 목록 시트(이동·삭제), BrowserScreen 리스트 썸네일, 편집기 결과물로의 메타데이터 복사(컷·속도 반영).
Out of scope: mkv 검은 화면(별도 진단), 모아보기 화면, 태그, 영상 외 뷰어의 신규 기능 연결, seek 히스토리 영속화, 플립·오버레이·프레임 레이아웃의 시간 영향(시간 불변이므로 없음).

# Paths
Implementation: core/database/build.gradle.kts, core/data/build.gradle.kts, core/editor/build.gradle.kts, core/editor/src/main, core/data/src/main, core/database/src/main, core/database/schemas, core/model/src/main, core/player/src/main/java, core/ui/src/main, core/designsystem/src/main, core/testing/src/main, feature/mainlayer/src/main, feature/sidelayer/src/main
Tests: core/editor/src/test, core/data/src/test, core/database/src/test, core/player/src/test, core/ui/src/test, feature/mainlayer/src/test, feature/sidelayer/src/test
Test command: ./gradlew :core:editor:testDebugUnitTest :core:data:testDebugUnitTest :core:database:testDebugUnitTest :core:player:testDebugUnitTest :core:ui:testDebugUnitTest :feature:mainlayer:testDebugUnitTest :feature:sidelayer:testDebugUnitTest verifyRoborazziDebug assembleDebug
Review evidence: R1 — 에뮬레이터 clip_tablet_1280x800 수동 절차(V-R1), 결과 agent-docs/spec-logs/0d4ae0216fe73383-review.md
Fuzzing: none — 외부 입력 파서 없음; 핑거프린트 입력은 임의 바이트지만 metamorphic 케이스로 대체
Mutation tool: none — 프로젝트에 Kotlin mutation 도구(pitest 등) 미설치; hand mutation 8–10개로 대체

# Signatures
object ContentFingerprint { const val CHUNK = 65536; fun of(size: Long, open: () -> InputStream): String }  // SHA-256 hex of (size LE 8 bytes || first min(CHUNK,size) bytes || last min(CHUNK, size-CHUNK) bytes if size>CHUNK)
interface MediaIdentityRepository { suspend fun resolve(path: String): String?; suspend fun onMoved(from: String, to: String) }
interface MediaMetadataRepository { fun observeFavorite(fp: String): Flow<Boolean>; suspend fun toggleFavorite(fp: String, kind: MediaKind); fun observeBookmarks(fp: String): Flow<List<Bookmark>>; suspend fun addBookmark(fp: String, kind: MediaKind, position: Long): Long; suspend fun removeBookmark(id: Long); fun observeAllFavorites(): Flow<List<Favorite>>; fun observeAllBookmarks(): Flow<List<Bookmark>> }
class SeekHistory(capacity: Int = 5) { val canBack: Boolean; val canForward: Boolean; fun record(from: Long); fun back(current: Long): Long?; fun forward(current: Long): Long? }
fun isTapSeek(valueChangeCount: Int): Boolean
fun mapSourceToOutputUs(spec: EditSpec, sourceUs: Long): Long?  // core:editor, 순수 함수; null = 잘려나간 위치
interface MediaMetadataRepository 추가: suspend fun copyTo(fromFp: String, toFp: String, mapPosition: (Long) -> Long?)
fun formatSize(bytes: Long): SizeText  // SizeText(value: String, unit: SizeUnit.MB|GB)
@Composable fun ViewerTopBar(title: String, badges: @Composable RowScope.() -> Unit, actions: @Composable RowScope.() -> Unit, ...)

## Pinned contract (v3)
- package com.doggy.clip_manager.core.model: data class Favorite(fingerprint: String, kind: MediaKind); data class Bookmark(id: Long, fingerprint: String, kind: MediaKind, position: Long); MediaKind.VIDEO/AUDIO/IMAGE
- package core.data: object ContentFingerprint
- package core.data.repository: interface MediaIdentityRepository, interface MediaMetadataRepository; internal class OfflineMediaIdentityRepository(identities: FileIdentityDao, transactions: MetadataTransactionDao, openStream: (File) -> InputStream) (+ secondary ctor without openStream); internal class OfflineMediaMetadataRepository(favorites: FavoriteDao, bookmarks: BookmarkDao, transactions: MetadataTransactionDao)
- package core.database: ClipDatabase (version 2) with fileIdentityDao(), favoriteDao(), bookmarkDao(), metadataTransactionDao(); top-level val MIGRATION_1_2 (manual Migration); tables file_identity(fingerprint PK, last_known_path UNIQUE, size, mtime_ms), favorite(fingerprint PK, kind), bookmark(id autoinc, fingerprint, kind, position). resolve stores path string as given (no canonicalisation).
- core.data.operation.FileOperationRepository(context, archives, identities: MediaIdentityRepository = no-op); onMoved(from.path, to.path) on successful Local file move into Directory
- package core.editor: fun mapSourceToOutputUs(spec, sourceUs): Long?; class EditMetadataCopier(identity: MediaIdentityRepository, metadata: MediaMetadataRepository) { suspend fun onStateChanged(spec: EditSpec, state: EditState) }; copyTo mapper operates on stored ms
- package core.player: class SeekHistory, fun isTapSeek(Int)
- package core.ui: formatSize, SizeText(value, unit), enum SizeUnit { MB, GB }; SizeBadge text "<value> <unit>" e.g. "1.5 GB"; fun interface ThumbnailLoader { suspend fun load(file: File, sizePx: Int): Bitmap? }; CompositionLocal LocalThumbnailLoader
- feature.mainlayer internal PlayerUiState(..., sizeBytes: Long?, isFavorite, bookmarks: List<Bookmark>, metadataEnabled, canSeekBack, canSeekForward); internal PlayerPaneLayout(uiState, onToggleControls, onTogglePlayback, onSkip, onSeekChange, onSeekFinished, videoContent, isFullscreen, onToggleFullscreen, onStartEdit: (() -> Unit)?, onToggleFavorite, onAddBookmark(positionMs), onRemoveBookmark(id), onSeekToBookmark(positionMs), onSeekBack, onSeekForward). Edit button shown iff onStartEdit != null; More button always.
- contentDescriptions (Korean resources): 북마크 추가, 좋아요 (selected semantics when favorite), 편집, 퀵 메뉴, 이전 탐색 위치로, 다음 탐색 위치로, 북마크 삭제. testTag "bookmarkMarker" per marker; bookmark sheet item text shows position as m:ss.
- feature.sidelayer internal BrowserScreen(..., thumbnailLoader: ThumbnailLoader = LocalThumbnailLoader.current); each row exposes testTag "entryThumbnail" when thumbnail shown else "entryIcon"; loader null or throw → entryIcon.
- feature.mainlayer internal class SeekGestureRecorder(history: SeekHistory) { fun onGestureStart(positionBeforeMs: Long); fun onChange(); fun onFinished() /* records positionBeforeMs iff isTapSeek(changeCount) */ } — PlayerPane uses it for F10.
- BrowserScreen has a `compact: Boolean` mode rendering CompactFileCell; F16 applies to both.
- Build: core/database test deps room-testing and test assets srcDir schemas; core/data test deps room-runtime/ktx.

# Functional Requirements
| id | requirement | priority | source |
| --- | --- | --- | --- |
| F1 | ContentFingerprint.of는 Signatures의 정의대로 계산; 크기 0 파일도 값 반환 | must | 사용자 답변 3 |
| F2 | resolve(path): 캐시 행(path,size,mtime 일치) 있으면 재계산 없이 반환 | must | 계획 |
| F3 | resolve(path): path 행이 있으나 size 또는 mtime이 다르면 재계산; 새 fp가 다르면 old fp의 Favorite/Bookmark를 새 fp로 rekey(트랜잭션), 새 fp에 이미 데이터가 있으면 병합(좋아요 OR, 북마크 합집합) | must | 사용자 답변 3 |
| F4 | resolve(path): 캐시에 없는 경로인데 fp가 기존 행과 같으면 그 행의 lastKnownPath를 갱신 | must | 계획 |
| F5 | FileOperationRepository 이동(move) 성공 시 onMoved(from,to) 호출로 lastKnownPath 갱신 | must | 사용자 답변 3 |
| F6 | 파일 없음/읽기 실패 시 resolve는 null, 예외 전파 없음 | must | 계획 |
| F7 | Room v1→v2: file_identity, favorite, bookmark 추가, recent_playback 보존 | must | 사용자 답변 2 |
| F8 | toggleFavorite 2회 → 원상태; addBookmark은 position 오름차순으로 observe | must | 계획 |
| F9 | SeekHistory: record는 back push+forward clear, capacity 초과 시 가장 오래된 것 삭제; back/forward는 현재 위치를 반대 스택에 넣고 이동 위치 반환, 비면 null | must | 요청 4 |
| F10 | onValueChange 1회 후 onValueChangeFinished면 탭 → seek 직전 위치 record; 2회 이상은 드래그 → 기록 안 함 | must | 요청 4 |
| F11 | 하단 컨트롤: Previous/Next 오른쪽에 뒤로/앞으로 버튼, can* false면 disabled | must | 요청 4 |
| F12 | formatSize: 1024 기준, < 1 GiB면 MB, 이상이면 GB, 소수 1자리(HALF_UP) | must | 요청 3 |
| F13 | 상단바: 제목 오른쪽 SizeBadge; 오른쪽 액션 순서 [북마크][좋아요][Edit][More] | must | 요청 3,5 |
| F14 | 북마크 탭 = 현재 위치 추가, 롱프레스 = 목록 시트(항목 탭 → seek, 삭제 버튼 → 제거); 트랙에 북마크 마커 | must | 계획 기본값 |
| F15 | fp 미해결 동안 북마크·좋아요 버튼 disabled | must | 계획 |
| F16 | 리스트 뷰 FileRow/CompactFileCell: 영상·이미지 파일은 썸네일, 실패/기타 파일은 entryIcon | must | 요청 2 |
| F17 | mapSourceToOutputUs: keepRanges를 순서대로 이어붙인 출력 타임라인; sourceUs가 어떤 keepRange [start,end)에도 없으면 null; 속하면 이전 keepRange들의 출력 길이 합 + 해당 keepRange 내 EditPlanner.speedSegments 기준 (구간 길이/speed) 누적(내림) | must | 사용자 답변(컷·속도 반영) |
| F18 | 편집 EditState.Completed 시 원본 fp → 결과 파일 fp로 copyTo: 좋아요 OR 복사, 북마크는 position(ms)*1000을 F17로 매핑해 null이면 버리고 아니면 /1000(내림) ms로 추가; 원본 데이터 유지. Failed/Cancelled면 복사 없음. 원본 fp 미해결이면 아무것도 안 함 | must | 사용자 답변 |

# Errors
- 파일 없음/IOException — resolve가 null 반환 — DB 변경 없음, 버튼 disabled
- 썸네일 디코딩 실패 — 예외 없이 entryIcon 표시 — 이후 스크롤에도 크래시 없음
- rekey 중 실패 — 트랜잭션 롤백 — old fp 데이터 그대로

# Cases
| id | level | input / state | expected result |
| --- | --- | --- | --- |
| C1 | normal | 동일 내용 두 경로 | 같은 fp |
| C2 | edge | 중간 바이트만 다른 두 200KB 파일 | 같은 fp (설계상 한계) |
| C3 | normal | 앞 1바이트 다른 파일 / 뒤 1바이트 다른 파일 / 크기만 다른 파일 | 각각 다른 fp |
| C4 | boundary | size 0, 1, 65535, 65536, 65537, 131072, 131073 | 정의대로의 독립 계산 값과 일치 |
| C5 | normal | 같은 path·size·mtime 두 번째 resolve | 스트림 open 0회 |
| C6 | normal | 좋아요+북마크 있는 파일 내용 수정 후 resolve | 새 fp로 데이터 이동, old fp 비어 있음 |
| C7 | edge | 새 fp에도 북마크 존재 시 rekey | 합집합, 좋아요 OR |
| C8 | normal | 앱 내 move 후 | lastKnownPath = 새 경로 |
| C9 | error | 존재하지 않는 경로 | null, DB 무변경 |
| C10 | normal | v1 DB에 recent_playback 행 후 마이그레이션 | 행 보존, 새 테이블 사용 가능 |
| C11 | boundary | SeekHistory record 6회 | back 5개, 가장 오래된 것 제거 |
| C12 | normal | record→back→forward | 원 위치 복귀, record 시 forward 비워짐 |
| C13 | boundary | 빈 스택 back/forward | null, can* false |
| C14 | boundary | isTapSeek 0,1,2 | false,true,false |
| C15b | boundary | formatSize 262144 (HALF_UP tie) | 0.3 MB |
| C15 | boundary | formatSize 0, 1048575, 1048576, 1073741823, 1073741824, 1610612736 | 0.0 MB, 1.0 MB, 1.0 MB, 1024.0 MB, 1.0 GB, 1.5 GB |
| C16 | normal | 영상 뷰어 레이아웃 스크린샷 | 배지·[북마크][좋아요][Edit][More]·뒤로/앞으로 배치 |
| C17 | error | 썸네일 로더 실패 행 | entryIcon 표시 |
| C18 | normal | fp null 상태 | 북마크/좋아요 disabled |
| C19 | normal | keep [0,10s),[20s,30s), speed 없음; source 5s, 25s | 5s, 15s |
| C20 | boundary | 같은 spec; source 10s, 20s, 19.999999s, 30s | null, 10s, null, null |
| C21 | normal | keep [0,10s), speed [2s,4s)×2; source 3s, 6s | 2.5s, 5s |
| C22 | edge | keep [0,10s), speed [2s,4s)×0.5; source 4s | 6s |
| C23 | normal | 원본 좋아요+북마크(1s, 15s) → keep [0,10s) 편집 완료 | 결과 fp 좋아요 true, 북마크 1s만 |
| C24 | error | 편집 Failed/Cancelled | 결과 fp에 복사 없음 |

# Quality Applicability
| ISO/IEC 25010:2023 characteristic | applicable | rationale |
| --- | --- | --- |
| Functional suitability | yes | 신규 기능 |
| Performance efficiency | yes | 대용량 영상 해시, 리스트 스크롤 |
| Compatibility | yes | 기존 DB 데이터 보존 |
| Interaction capability | yes | 버튼 disabled 상태, 리소스 문자열 |
| Reliability | yes | 썸네일/IO 실패 내성 |
| Security | no | 외부 입력·권한 변경 없음 |
| Maintainability | yes | 미디어 무관 재사용 구조 |
| Flexibility | no | 플랫폼 이식 요구 없음 |
| Safety | no | 물리 위험 없음 |

# Quality Requirements
| id | characteristic / subcharacteristic | target and context | measure method / inputs / unit | threshold and direction | evidence: automated, review, mutation | source |
| --- | --- | --- | --- | --- | --- | --- |
| Q1 | Performance / resource utilization | ContentFingerprint, 10 MiB 입력 | 계측 InputStream이 읽힌 바이트 수, bytes | ≤ 131072 | 자동(V7), mutation | 계획 |
| Q2 | Performance / time behaviour | resolve 캐시 적중 | 스트림 open 횟수 | = 0 | 자동(V3) | 계획 |
| Q3 | Compatibility / co-existence | v1→v2 마이그레이션 | MigrationTestHelper로 recent_playback 행 수 | 전후 동일 | 자동(V6) | 사용자 답변 2 |
| Q4 | Reliability / fault tolerance | 썸네일·IO 실패 | 예외 전파 여부 | 0건 | 자동(V5,V13) | 계획 |
| Q5 | Interaction / operability | 사용 불가 버튼 | disabled 상태 노출 | 해당 상태 전부 disabled | 자동(V11,V12) | 계획 |
| Q6 | Maintainability / reusability | SeekHistory, MediaMetadataRepository | Android/영상 의존 import 여부 (리뷰) | SeekHistory는 android.* import 0, 저장소 API에 영상 전용 타입 0 | 리뷰 R1 | 요청 후반 |

# Verification Obligations
| id | parent requirement/Case ids | variant and target surface | test layer and selection policy | ISO/IEC/IEEE 29119-4 technique | coverage items | coverage target | observation and expected result | evidence procedure |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| V1 | F1, C1, C2, C3 | ContentFingerprint.of | unit, 전부 | metamorphic | MR-same-content, MR-mid-diff-equal, MR-head-diff, MR-tail-diff, MR-size-diff | 100% | 관계 성립 | core/data 단위 테스트 |
| V2 | F1, C4 | ContentFingerprint.of 크기 경계 | unit, 전부 | boundary value 3-value (CHUNK, 2·CHUNK 주변) | 0,1,65535,65536,65537,131071,131072,131073 | 100% | 테스트 내부 독립 구현(MessageDigest 직접)과 일치 | core/data 단위 테스트 |
| V3 | F2, F3, F4, F6, C5, C6, C9, Q2 | MediaIdentityRepository.resolve (fake DAO 또는 in-memory Room, 실제 파일) | unit/integration(Robolectric) | decision table | R-hit, R-changed-same-fp, R-changed-new-fp, R-new-path-known-fp, R-new-path-new-fp, R-missing | 100% | 반환값·open 횟수·DB 상태 | core/data 테스트 |
| V4 | F3, C6, C7 | rekey 병합 | integration(in-memory Room) | equivalence partitioning | target-empty, target-has-bookmarks, target-has-favorite, both-favorite | 100% | 결과 DB 상태 | core/data 또는 core/database 테스트 |
| V5 | Errors(rekey 롤백), Q4 | rekey 중 실패 | integration | error guessing | 중간 예외 주입 시 old 데이터 보존 | none — experience-based | old fp 데이터 유지 | core/data 테스트 |
| V6 | F7, C10, Q3 | Room migration 1→2 | integration(Robolectric MigrationTestHelper) | scenario | v1 데이터 → v2 검증 | 100% | 행 보존, 새 DAO insert/select 성공 | core/database 테스트 |
| V7 | Q1 | 10 MiB 계측 스트림 | unit | boundary value 2-value | 131072 이하 | 100% | 읽힌 바이트 ≤ 131072 | core/data 테스트 |
| V8 | F5, C8 | FileOperationRepository move → onMoved | unit(fake identity repo) | equivalence partitioning | move-success, move-failure(호출 없음), copy(호출 없음) | 100% | 호출 인자 | core/data 테스트 |
| V9 | F8 | MediaMetadataRepository | integration(in-memory Room) | state transition | fav off→on→off, bookmark add×3 정렬, remove | 100% transitions | Flow 값 | core/data 테스트 |
| V10 | F9, C11–C13 | SeekHistory | unit | state transition | S-empty, S-back-only, S-both, S-full; transitions record/back/forward 각 상태 | 100% transitions | 반환값·can* | core/player 테스트 |
| V11 | F10, F11, C14, Q5 | isTapSeek + 버튼 enabled | unit + Compose UI(Robolectric) | boundary value 3-value | 0,1,2 / 빈 스택 disabled, 기록 후 back enabled | 100% | 반환·semantics | core/player, feature/mainlayer 테스트 |
| V12 | F13, F14, F15, C16, C18 | PlayerPaneLayout | Compose UI + Roborazzi | scenario | 액션 순서, 배지 텍스트, 북마크 탭→onAddBookmark(position), 롱프레스→시트, 시트 항목 탭→onSeek, 삭제→onRemove, fp null disabled, 마커 렌더 | 100% | 콜백·semantics·스크린샷 | feature/mainlayer 테스트 |
| V13 | F16, C17, Q4 | BrowserScreen 리스트 행 | Compose UI(Robolectric)+Roborazzi, 주입 가능한 썸네일 로더 | equivalence partitioning + each choice over layout {FileRow, Compact} | video-success, image-success, loader-failure, non-media; each in FileRow and Compact | 100% | 썸네일 vs entryIcon semantics | feature/sidelayer 테스트 |
| V14 | F12, C15 | formatSize | unit | boundary value 3-value | C15 값 6개 + 1048575/1048577 | 100% | 문자열·단위 | core/ui 테스트 |
| V15 | F17, C19–C22 | mapSourceToOutputUs | unit | boundary value 3-value + equivalence partitioning | 경계: keep start/end±1µs, speed 경계; 파티션: gap, keep 1x, speed>1, speed<1, 두번째 keep | 100% | 테스트 내 수기 계산 기대값 | core/editor 단위 테스트 |
| V16 | F18, C23, C24 | 편집 완료 → copyTo (fake repo) | unit | decision table | Completed+fp있음, Completed+fp없음, Failed, Cancelled, 북마크 매핑 null/non-null | 100% | repo 호출·결과 | core/editor 또는 core/data 테스트 |
| V17 | F10 | SeekGestureRecorder + SeekHistory (real) | unit | state transition | tap(1 change)→record before-pos; drag(≥2)→none; 0 changes→none; two consecutive gestures reset count | 100% | history.back(current) result / canBack | feature/mainlayer 테스트 |
| V-R1 | Q6, I1–I4 | 실제 앱 | 에뮬레이터 수동 | scenario | 리스트 썸네일, 배지, 클릭 seek 뒤로/앞으로(드래그는 기록 안 됨), 편집 완료 후 결과물에 좋아요·북마크(컷 반영) 복사됨(F18 EditService wiring), 북마크 추가·이동·삭제, 좋아요 재시작 후 유지; Q6 import 검사 | 100% | 기대 동작 관찰 | review.md 기록 |

# Assumptions and Defaults
| id | decision | evidence and uncertainty | brief v<n> — approved / vetoed → <answer> / user answer |
| --- | --- | --- | --- |
| A1 | mkv 제외, 별도 진단 | 원인 미확정 | user answer |
| A2 | Room 스키마(position Long 공용) | — | user answer |
| A3 | fp = size+앞64K+뒤64K SHA-256, 자동 갱신 | 편집기는 새 파일 출력(VideoEditor OutputNaming)이라 in-place 변경은 외부 앱/덮어쓰기 경로 | user answer |
| A4 | 북마크 탭=추가, 롱프레스=목록 | — | brief v1 — approved |
| A5 | 탭 판정 = onValueChange 1회 | Slider는 탭 시 1회 호출 | brief v1 — approved |
| A6 | 1024 기준, 소수 1자리 | — | brief v1 — approved |
| A7 | 편집 결과물에 좋아요 복사, 북마크는 컷·속도 반영 재계산(잘린 구간 버림) | — | user answer (brief v1 veto) |
| A8 | rekey 충돌 시 병합(좋아요 OR, 북마크 합집합) | 데이터 손실 방지 우선 | brief v1 — approved |
| A9 | mutation tool 없음 → hand mutation만 | 도구 미설치 | brief v1 — approved |

# Traceability
| requirement id | Case ids | obligation ids | evidence procedure |
| --- | --- | --- | --- |
| F1 | C1–C4 | V1, V2, V7 | unit |
| F2–F4, F6 | C5, C6, C9 | V3 | unit/integration |
| F3 | C6, C7 | V4, V5 | integration |
| F5 | C8 | V8 | unit |
| F7 | C10 | V6 | integration |
| F8 | — | V9 | integration |
| F9 | C11–C13 | V10 | unit |
| F10, F11 | C14 | V11, V17 | unit/UI |
| F12 | C15 | V14 | unit |
| F17 | C19–C22 | V15 | unit |
| F18 | C23, C24 | V16 | unit |
| F13–F15 | C16, C18 | V12 | UI/screenshot |
| F16 | C17 | V13 | UI/screenshot |
| Q6 | — | V-R1 | review |

# Workflow Control
| item | value |
| --- | --- |
| correction batches used | 2 |
| verifier invocations | 2 |
| open finding ids (after audit 2) | none (advisory A-1: PlayerPane→SeekGestureRecorder routing not Compose-tested) |
| open finding ids | none |

Audit state (one entry per obligation; retain prior decisions in the execution ledger):
| obligation id | spec version | evidence references and revision | accepted / open / invalidated / pending | rationale and mutation outcome | dependencies and reopening evidence |
| --- | --- | --- | --- | --- | --- |
| V1, V2, V4–V10, V12, V14 | 3 | audit 1 | accepted | verifier 1 | 테스트/헬퍼 불변 시 유지 |
| V3, V11, V13, V15, V16 | 3 | audit 1 | open | E1,E2 (V3); S1 (V11,V16); S2 (V13); E3 (V15) | v4 수정 후 재감사 |
| V3, V11, V13, V15, V16, V17 | 4 | audit 2 | accepted | verifier 2 pass; mutations M1–M11 killed | — |
| V-R1 | 4 | spec-logs/0d4ae0216fe73383-review.md | accepted | emulator review + user-observed F18 | — |

Execution ledger (append attempts; preserve failed approaches):
| attempt | finding / failure signature | cause hypothesis | changed approach / new evidence | result / disposition |
| --- | --- | --- | --- | --- |
| 1 | D1: P5 small screen(1080x1920) — 히스토리 버튼 화면 밖, 전체화면 버튼이 Next와 겹침 (screenshot 관찰) | 하단 Row 7버튼 고정폭 초과 | 구현: 좁은 폭에서 모든 컨트롤이 겹치지 않고 표시; 테스트: V11에 좁은 폭 표시·비겹침 semantic 단언 추가 | 360dp에서 1px 겹침 재발 → 정수 px 바닥 처리로 해결, PlayerControlsLayoutTest 3종 통과, P5 baseline 재기록 |

# Version Log
## v1
- 초안: 계획 1-mkv-federated-lagoon.md 및 사용자 답변(1 mkv 분리, 2 Room 수용, 3 해시+자동 갱신).

## v2
- 사용자 veto: 편집 결과물에 메타데이터 복사(F17, F18, C19–C24, V15, V16, I7, A7). 나머지 승인 → active.

## v3
- contract-only: 테스트·구현 간 API 이름 불일치 해소용 Pinned contract, testTag/표시 형식 고정, build 파일 Implementation 경로 추가, C15b(HALF_UP 타이) 추가. 행위 변경 없음.

## v4
- contract-only (verifier S1, S2): F10 wiring surface SeekGestureRecorder + V17; F18 EditService wiring은 V-R1 수동 확인으로 명시; V13에 Compact 변형 추가. 행위 변경 없음.

## v4 (close)
- 사용자 요청으로 좋아요 선택 시 빨간색 tint 추가(시각 변경, 행위 요구사항 불변). 완료.
