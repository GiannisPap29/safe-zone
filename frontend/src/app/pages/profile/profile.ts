import { Component, DestroyRef, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { of, switchMap, tap } from 'rxjs';
import { toApiError } from '../../core/http/api-error';
import { User } from '../../core/models/auth';
import { UserProfileService } from '../../core/services/user-profile';
import { MediaService } from '../../core/services/media';
import { ALLOWED_IMAGE_TYPES, checkImageFile } from '../../core/utils/image-file';

@Component({
  imports: [
    ReactiveFormsModule,
    MatFormFieldModule,
    MatInputModule,
    MatIconModule,
    MatProgressSpinnerModule,
  ],
  selector: 'app-profile',
  styleUrl: './profile.scss',
  templateUrl: './profile.html',
})
export class Profile {
  private readonly profileService = inject(UserProfileService);
  private readonly mediaService = inject(MediaService);
  private uploadedAvatarUrl: string | null = null;

  protected readonly profile = signal<User | null>(null);
  protected readonly loading = signal(true);
  protected readonly errorMessage = signal('');

  private readonly formBuilder = inject(FormBuilder);

  protected readonly profileForm = this.formBuilder.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(100), Validators.pattern(/\S/)]],
  });

  protected readonly saving = signal(false);
  protected readonly saveError = signal('');
  protected readonly successMessage = signal('');
  protected readonly acceptedImageTypes = ALLOWED_IMAGE_TYPES.join(',');
  protected readonly selectedAvatar = signal<{ file: File; previewUrl: string } | null>(null);
  protected readonly avatarError = signal('');
  protected readonly uploadingAvatar = signal(false);
  protected readonly avatarSuccess = signal('');

  constructor() {
    inject(DestroyRef).onDestroy(() => this.clearAvatarSelection());
    this.loadProfile();
  }

  protected onAvatarChosen(event: Event): void {
    if (this.profile()?.role !== 'SELLER' || this.uploadingAvatar() || this.saving()) {
      return;
    }

    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }

    this.avatarError.set('');
    const problem = checkImageFile(file);
    if (problem) {
      this.avatarError.set(problem);
      return;
    }

    this.clearAvatarSelection();
    this.avatarSuccess.set('');
    this.selectedAvatar.set({ file, previewUrl: URL.createObjectURL(file) });
  }

  protected cancelAvatar(): void {
    if (this.uploadingAvatar()) {
      return;
    }
    this.clearAvatarSelection();
    this.avatarError.set('');
  }

  protected uploadAvatar(): void {
    const selection = this.selectedAvatar();
    if (
      !selection ||
      this.profile()?.role !== 'SELLER' ||
      this.uploadingAvatar() ||
      this.saving()
    ) {
      return;
    }

    this.uploadingAvatar.set(true);
    this.avatarError.set('');
    this.avatarSuccess.set('');

    // Reuse the uploaded URL if linking it to the profile failed on an earlier attempt.
    const avatarUrl = this.uploadedAvatarUrl
      ? of(this.uploadedAvatarUrl)
      : this.mediaService.uploadAvatar(selection.file).pipe(
          tap((media) => {
            this.uploadedAvatarUrl = media.url;
          }),
          switchMap((media) => of(media.url)),
        );

    avatarUrl.pipe(switchMap((avatar) => this.profileService.updateProfile({ avatar }))).subscribe({
      next: (user) => {
        this.profile.set(user);
        this.clearAvatarSelection();
        this.avatarSuccess.set('Your profile photo has been updated.');
        this.uploadingAvatar.set(false);
      },
      error: (error: unknown) => {
        const message = toApiError(error).message;
        this.avatarError.set(
          this.uploadedAvatarUrl
            ? `Your image was uploaded, but your profile could not be updated. Try again to finish saving it. ${message}`
            : message,
        );
        this.uploadingAvatar.set(false);
      },
    });
  }

  private clearAvatarSelection(): void {
    const selection = this.selectedAvatar();
    if (selection) {
      URL.revokeObjectURL(selection.previewUrl);
    }
    this.selectedAvatar.set(null);
    this.uploadedAvatarUrl = null;
  }

  protected loadProfile(): void {
    this.loading.set(true);
    this.errorMessage.set('');

    this.profileService.getProfile().subscribe({
      next: (user) => {
        this.profile.set(user);
        this.profileForm.reset({ name: user.name });
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.errorMessage.set(toApiError(error).message);
        this.loading.set(false);
      },
    });
  }

  protected saveProfile(): void {
    if (this.saving() || this.uploadingAvatar()) {
      return;
    }

    this.saveError.set('');
    this.successMessage.set('');

    if (this.profileForm.invalid) {
      this.profileForm.markAllAsTouched();
      return;
    }

    this.saving.set(true);

    const name = this.profileForm.controls.name.value.trim();

    this.profileService.updateProfile({ name }).subscribe({
      next: (user) => {
        this.profile.set(user);
        this.profileForm.reset({ name: user.name });
        this.successMessage.set('Your profile has been updated.');
        this.saving.set(false);
      },
      error: (error: unknown) => {
        this.saveError.set(toApiError(error).message);
        this.saving.set(false);
      },
    });
  }
}
