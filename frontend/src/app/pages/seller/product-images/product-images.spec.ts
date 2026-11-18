import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { MediaService } from '../../../core/services/media';
import { ProductImages } from './product-images';

describe('ProductImages', () => {
  let fixture: ComponentFixture<ProductImages>;
  let element: HTMLElement;
  const media = { getProductImages: vi.fn(), uploadProductImage: vi.fn(), delete: vi.fn() };
  const snackOpen = vi.fn();

  beforeEach(async () => {
    Object.values(media).forEach((fn) => fn.mockReset());
    snackOpen.mockReset();
    media.getProductImages.mockReturnValue(
      of([{ id: 'm1', url: '/api/media/images/m1', productId: 'p1' }]),
    );
    URL.createObjectURL = vi.fn(() => 'blob:preview');
    URL.revokeObjectURL = vi.fn();

    await TestBed.configureTestingModule({
      imports: [ProductImages],
      providers: [
        { provide: MediaService, useValue: media },
        { provide: MatSnackBar, useValue: { open: snackOpen } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ProductImages);
    fixture.componentRef.setInput('productId', 'p1');
    element = fixture.nativeElement;
    await fixture.whenStable();
  });

  afterEach(() => vi.restoreAllMocks());

  function choose(file: File): void {
    const input = element.querySelector<HTMLInputElement>('input[type="file"]')!;
    Object.defineProperty(input, 'files', { value: [file], configurable: true });
    input.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  it("shows the product's images, the first as cover", () => {
    expect(media.getProductImages).toHaveBeenCalledWith('p1');
    expect(element.querySelectorAll('.image-tile').length).toBe(1);
    expect(element.querySelector('.cover-badge')).not.toBeNull();
  });

  it('rejects a wrong type or a file over 2 MB before calling the API', () => {
    choose(new File(['<svg/>'], 'logo.svg', { type: 'image/svg+xml' }));
    choose(new File([new Uint8Array(2 * 1024 * 1024 + 1)], 'big.png', { type: 'image/png' }));

    expect(snackOpen).toHaveBeenCalledTimes(2);
    expect(snackOpen.mock.calls[1][0]).toContain('The maximum is 2 MB');
    expect(element.querySelector('.preview')).toBeNull();
    expect(media.uploadProductImage).not.toHaveBeenCalled();
  });

  it('previews the chosen image, then uploads it', async () => {
    const png = new File([new Uint8Array(100)], 'photo.png', { type: 'image/png' });
    media.uploadProductImage.mockReturnValue(
      of({ id: 'm2', url: '/api/media/images/m2', productId: 'p1' }),
    );

    choose(png);
    expect(element.querySelector<HTMLImageElement>('.preview img')!.getAttribute('src')).toBe(
      'blob:preview',
    );

    element.querySelector<HTMLButtonElement>('.upload-button')!.click();
    await fixture.whenStable();

    expect(media.uploadProductImage).toHaveBeenCalledWith(png, 'p1');
    expect(element.querySelectorAll('.image-tile').length).toBe(2);
    expect(element.querySelector('.preview')).toBeNull();
  });

  it('explains a failed upload and keeps the preview', async () => {
    media.uploadProductImage.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { status: 400, message: 'File content is not a valid PNG image' },
          }),
      ),
    );

    choose(new File([new Uint8Array(100)], 'fake.png', { type: 'image/png' }));
    element.querySelector<HTMLButtonElement>('.upload-button')!.click();
    await fixture.whenStable();

    expect(snackOpen.mock.calls.at(-1)?.[0]).toBe('File content is not a valid PNG image');
    expect(element.querySelector('.preview')).not.toBeNull();
  });

  it('removes an image after confirmation', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    media.delete.mockReturnValue(of(undefined));

    element.querySelector<HTMLButtonElement>('.remove-button')!.click();
    await fixture.whenStable();

    expect(media.delete).toHaveBeenCalledWith('m1');
    expect(element.querySelectorAll('.image-tile').length).toBe(0);
  });
});
