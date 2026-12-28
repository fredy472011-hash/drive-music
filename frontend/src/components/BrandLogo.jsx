export default function BrandLogo({ className = 'brand-logo' }) {
  return (
    <img
      src="/favicon.svg"
      alt=""
      aria-hidden="true"
      className={className}
      draggable={false}
    />
  );
}
