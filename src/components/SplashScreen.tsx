import React, { useEffect } from 'react';
import { PyThrowLogo } from './PyThrowLogo';

interface SplashScreenProps {
  onComplete: () => void;
}

export const SplashScreen: React.FC<SplashScreenProps> = ({ onComplete }) => {
  useEffect(() => {
    const timer = window.setTimeout(onComplete, 1200);
    return () => window.clearTimeout(timer);
  }, [onComplete]);

  return (
    <div
      onClick={onComplete}
      className="h-full w-full bg-[#101418] flex flex-col items-center justify-between py-16 px-6 cursor-pointer select-none"
    >
      <div />
      <div className="w-[150px] h-[150px] rounded-[32px] overflow-hidden">
        <PyThrowLogo className="w-full h-full" />
      </div>
      <div className="text-center space-y-2">
        <p className="text-xs text-[#B7C0CA]">Offline Python Learning Platform</p>
        <p className="text-xs text-[#8C98A7] tabular-nums">v3.13.1</p>
      </div>
    </div>
  );
};
