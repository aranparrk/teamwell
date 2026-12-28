/** 파일 크기 상한 10MB(서버와 같다) */
export const MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024;

export const MAX_PHOTO_COUNT = 10;
/** 사진 합계 크기 상한 50MB(서버와 같다) */
export const MAX_PHOTO_TOTAL_BYTES = 50 * 1024 * 1024;
const PHOTO_TYPES = ["image/jpeg", "image/png"];

/**
 * 고른 파일이 제출 기준에 맞는지 본다. 파일 내용까지 보는 최종 검사는 서버가 한다.
 * @param {File | null} file
 * @returns {string | null} 문제가 있으면 안내 문구, 없으면 null
 */
export function getFileError(file) {
  if (!file) return "PDF 파일을 선택해 주세요.";
  if (file.type !== "application/pdf") return "PDF 파일만 올릴 수 있어요.";
  if (file.size === 0) return "빈 파일이에요. 다른 파일을 선택해 주세요.";
  if (file.size > MAX_FILE_SIZE_BYTES) {
    return "10MB 이하 파일만 올릴 수 있어요.";
  }
  return null;
}

/**
 * 고른 사진들이 제출 기준에 맞는지 본다. 크게 넘긴 요청은 서버 문구 대신 연결 오류로 보일 수 있어
 * 보내기 전에 여기서 막는다.
 * @param {File[]} photos
 * @returns {string | null} 문제가 있으면 안내 문구, 없으면 null
 */
export function getPhotoError(photos) {
  if (photos.length === 0) return "사진을 선택해 주세요.";
  if (photos.length > MAX_PHOTO_COUNT) {
    return "사진은 10장까지 올릴 수 있어요.";
  }
  if (photos.some((photo) => !PHOTO_TYPES.includes(photo.type))) {
    return "JPG·PNG로 올려 주세요.";
  }
  if (photos.some((photo) => photo.size === 0)) {
    return "빈 사진이 있어요. 빼고 다시 선택해 주세요.";
  }
  if (photos.some((photo) => photo.size > MAX_FILE_SIZE_BYTES)) {
    return "사진 한 장은 10MB 이하만 올릴 수 있어요.";
  }
  const totalBytes = photos.reduce((sum, photo) => sum + photo.size, 0);
  if (totalBytes > MAX_PHOTO_TOTAL_BYTES) {
    return "사진 합계는 50MB 이하만 올릴 수 있어요.";
  }
  return null;
}

/** 파일 크기를 "1.8MB", "320KB"처럼 보여 준다. */
export function formatFileSize(bytes) {
  const megabyte = 1024 * 1024;
  return bytes >= megabyte
    ? `${(bytes / megabyte).toFixed(1)}MB`
    : `${Math.max(1, Math.round(bytes / 1024))}KB`;
}
