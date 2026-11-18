import { checkImageFile, MAX_IMAGE_BYTES } from './image-file';

function file(type: string, size: number): File {
  return new File([new Uint8Array(size)], 'picture', { type });
}

describe('checkImageFile', () => {
  it('accepts JPEG, PNG, GIF and WEBP up to 2 MB', () => {
    for (const type of ['image/jpeg', 'image/png', 'image/gif', 'image/webp']) {
      expect(checkImageFile(file(type, 1000))).toBeNull();
    }
    expect(checkImageFile(file('image/png', MAX_IMAGE_BYTES))).toBeNull();
  });

  it('rejects other types, including SVG', () => {
    expect(checkImageFile(file('image/svg+xml', 100))).toContain('Only JPEG, PNG, GIF and WEBP');
    expect(checkImageFile(file('application/pdf', 100))).toContain('Only JPEG, PNG, GIF and WEBP');
  });

  it('rejects empty files and files over 2 MB', () => {
    expect(checkImageFile(file('image/png', 0))).toBe('This file is empty.');
    expect(checkImageFile(file('image/png', MAX_IMAGE_BYTES + 1))).toContain('The maximum is 2 MB');
  });
});
