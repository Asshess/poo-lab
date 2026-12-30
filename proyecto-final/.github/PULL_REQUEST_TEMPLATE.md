## Qué cambia

(Resumen en una o dos líneas. Si arregla un bug, enlaza el issue.)

## Por qué

(El motivo del cambio; si es una decisión de diseño, anótala también en `docs/decisiones.md`.)

## Checklist (AGENTS.md)

- [ ] `mvn -q verify` pasa (no desactives tests ni comentes código para que pase)
- [ ] Hay tests para lo nuevo
- [ ] Respeta las reglas de arquitectura (`client → core ← server`, servidor autoritativo, determinismo)
- [ ] Javadoc en lo público; sin `TODO` sin issue asociado
- [ ] Si cambia una clase pública de `core`, el UML de `docs/uml/` está actualizado
- [ ] Si se usó IA para código o assets, hay una fila en `AI-LOG.md`
- [ ] PR de menos de ~400 líneas cuando se pueda; revisado por otra persona del equipo