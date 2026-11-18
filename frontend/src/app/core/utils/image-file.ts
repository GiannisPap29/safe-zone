// Upload checks in the browser before calling the API (R-FE-09). media-service checks again
// (type allow-list, magic bytes, 2 MB), so these only give faster, clearer feedback.

export const ALLOWED_IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/gif', 'image/webp'];
export const MAX_IMAGE_BYTES = 2 * 1024 * 1024;

// Returns a message for the user, or null when the file can be uploaded
export function checkImageFile(file: File): string | null {
  if (!ALLOWED_IMAGE_TYPES.includes(file.type)) {
    return 'Only JPEG, PNG, GIF and WEBP images are allowed.';
  }
  if (file.size === 0) {
    return 'This file is empty.';
  }
  if (file.size > MAX_IMAGE_BYTES) {
    return `This image is ${(file.size / 1024 / 1024).toFixed(1)} MB. The maximum is 2 MB.`;
  }
  return null;
}
