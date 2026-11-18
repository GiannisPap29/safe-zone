import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { User } from '../../core/models/auth';
import { MediaService } from '../../core/services/media';
import { UserProfileService } from '../../core/services/user-profile';
import { Profile } from './profile';

describe('Profile', () => {
  let fixture: ComponentFixture<Profile>;
  let element: HTMLElement;

  const user: User = {
    id: 'seller-1',
    name: 'Andreas',
    email: 'seller@example.com',
    role: 'SELLER',
    avatar: null,
  };

  const profileService = {
    getProfile: vi.fn(),
    updateProfile: vi.fn(),
  };

  const mediaService = {
    uploadAvatar: vi.fn(),
  };

  beforeEach(async () => {
    profileService.getProfile.mockReset().mockReturnValue(of(user));
    profileService.updateProfile.mockReset();
    mediaService.uploadAvatar.mockReset();

    vi.stubGlobal(
      'URL',
      class extends URL {
        static override createObjectURL(): string {
          return 'blob:avatar-preview';
        }

        static override revokeObjectURL(): void {}
      },
    );

    await TestBed.configureTestingModule({
      imports: [Profile],
      providers: [
        {
          provide: UserProfileService,
          useValue: profileService,
        },
        {
          provide: MediaService,
          useValue: mediaService,
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(Profile);
    element = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  });

  afterEach(() => {
    fixture.destroy();
    vi.unstubAllGlobals();
  });

  function chooseAvatar(file: File): void {
    const input = element.querySelector<HTMLInputElement>('input[type="file"]')!;
    Object.defineProperty(input, 'files', {
      value: [file],
      configurable: true,
    });
    input.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  function uploadAvatar(): void {
    element.querySelector<HTMLButtonElement>('.avatar-actions .save-button')!.click();
    fixture.detectChanges();
  }

  function enterName(name: string): void {
    const input = element.querySelector<HTMLInputElement>('#profile-name')!;
    input.value = name;
    input.dispatchEvent(new Event('input'));
  }

  function submitForm(): void {
    element
      .querySelector('form')!
      .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    fixture.detectChanges();
  }

  it('loads and displays the current profile', () => {
    expect(profileService.getProfile).toHaveBeenCalledOnce();
    expect(element.textContent).toContain(user.email);
    expect(element.querySelector<HTMLInputElement>('#profile-name')!.value).toBe(user.name);
  });

  it('rejects a name containing only spaces', () => {
    enterName('   ');
    submitForm();

    expect(profileService.updateProfile).not.toHaveBeenCalled();
    expect(element.textContent).toContain('Enter a name that is not blank.');
  });

  it('saves the trimmed name and displays success', () => {
    profileService.updateProfile.mockReturnValue(of({ ...user, name: 'Andreas Updated' }));

    enterName('  Andreas Updated  ');
    submitForm();

    expect(profileService.updateProfile).toHaveBeenCalledWith({
      name: 'Andreas Updated',
    });
    expect(element.textContent).toContain('Your profile has been updated.');
  });
  it('hides avatar controls from clients', () => {
    profileService.getProfile.mockReturnValue(of({ ...user, role: 'CLIENT' }));

    fixture.destroy();
    fixture = TestBed.createComponent(Profile);
    element = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();

    expect(element.querySelector('.avatar-section')).toBeNull();
  });

  it('rejects invalid file types and oversized images', () => {
    chooseAvatar(new File(['text'], 'document.pdf', { type: 'application/pdf' }));

    expect(element.textContent).toContain('Only JPEG, PNG, GIF and WEBP images are allowed.');

    chooseAvatar(
      new File([new Uint8Array(2 * 1024 * 1024 + 1)], 'large.png', { type: 'image/png' }),
    );

    expect(element.textContent).toContain('The maximum is 2 MB.');
    expect(mediaService.uploadAvatar).not.toHaveBeenCalled();
    expect(profileService.updateProfile).not.toHaveBeenCalled();
  });

  it('uploads an avatar and saves its URL to the profile', () => {
    const file = new File(['image'], 'avatar.png', { type: 'image/png' });
    const url = '/api/media/images/avatar-1';

    mediaService.uploadAvatar.mockReturnValue(of({ id: 'avatar-1', url, productId: null }));
    profileService.updateProfile.mockReturnValue(of({ ...user, avatar: url }));

    chooseAvatar(file);
    uploadAvatar();

    expect(mediaService.uploadAvatar).toHaveBeenCalledWith(file);
    expect(profileService.updateProfile).toHaveBeenCalledWith({ avatar: url });
    expect(
      element.querySelector<HTMLImageElement>('.avatar-preview img')!.getAttribute('src'),
    ).toBe(url);
    expect(element.textContent).toContain('Your profile photo has been updated.');
  });

  it('retries the profile update without uploading the image again', () => {
    const url = '/api/media/images/avatar-1';

    mediaService.uploadAvatar.mockReturnValue(of({ id: 'avatar-1', url, productId: null }));
    profileService.updateProfile
      .mockReturnValueOnce(throwError(() => new Error('Profile update failed')))
      .mockReturnValueOnce(of({ ...user, avatar: url }));

    chooseAvatar(new File(['image'], 'avatar.png', { type: 'image/png' }));
    uploadAvatar();

    expect(element.textContent).toContain(
      'Your image was uploaded, but your profile could not be updated.',
    );

    uploadAvatar();

    expect(mediaService.uploadAvatar).toHaveBeenCalledOnce();
    expect(profileService.updateProfile).toHaveBeenCalledTimes(2);
    expect(profileService.updateProfile).toHaveBeenLastCalledWith({ avatar: url });
    expect(element.textContent).toContain('Your profile photo has been updated.');
  });
});
