import { HttpClient } from '@angular/common/http';
import { inject, Service } from '@angular/core';
import { Observable } from 'rxjs';
import { Media } from '../models/media';

@Service()
export class MediaService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/media/images';

  getProductImages(productId: string): Observable<Media[]> {
    return this.http.get<Media[]>(this.apiUrl, { params: { productId } });
  }

  // Seller only: multipart field "file", plus "productId" to attach it to that product
  uploadProductImage(file: File, productId: string): Observable<Media> {
    const body = new FormData();
    body.append('file', file);
    body.append('productId', productId);
    return this.http.post<Media>(this.apiUrl, body);
  }

  uploadAvatar(file: File): Observable<Media> {
    const body = new FormData();
    body.append('file', file);

    return this.http.post<Media>(this.apiUrl, body);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}
