import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MediaService } from './media';

describe('MediaService', () => {
  let service: MediaService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });

    service = TestBed.inject(MediaService);
    http = TestBed.inject(HttpTestingController);
  });

  it('requests the images of one product', () => {
    service.getProductImages('p1').subscribe((images) => {
      expect(images).toEqual([{ id: 'm1', url: '/api/media/images/m1', productId: 'p1' }]);
    });

    const request = http.expectOne('/api/media/images?productId=p1');
    expect(request.request.method).toBe('GET');
    request.flush([{ id: 'm1', url: '/api/media/images/m1', productId: 'p1' }]);
    http.verify();
  });

  it('uploads an avatar as multipart without productId and returns its URL', () => {
    const file = new File(['image'], 'avatar.png', { type: 'image/png' });
    const media = {
      id: 'avatar-1',
      url: '/api/media/images/avatar-1',
      productId: null,
    };

    service.uploadAvatar(file).subscribe((response) => {
      expect(response).toEqual(media);
    });

    const request = http.expectOne('/api/media/images');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toBeInstanceOf(FormData);

    const body = request.request.body as FormData;
    expect(body.get('file')).toBe(file);
    expect(body.has('productId')).toBe(false);
    // The browser supplies the multipart boundary automatically.
    expect(request.request.headers.has('Content-Type')).toBe(false);

    request.flush(media);
    http.verify();
  });

  it('uploads a product image as multipart with productId, and deletes by id', () => {
    const file = new File(['x'], 'photo.png', { type: 'image/png' });
    service.uploadProductImage(file, 'p1').subscribe();

    const upload = http.expectOne('/api/media/images');
    expect(upload.request.method).toBe('POST');
    const body = upload.request.body as FormData;
    expect(body.get('file')).toBe(file);
    expect(body.get('productId')).toBe('p1');
    upload.flush({});

    service.delete('m1').subscribe();
    expect(http.expectOne('/api/media/images/m1').request.method).toBe('DELETE');
    http.verify();
  });
});
