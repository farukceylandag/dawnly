# Add or change UI text
1. Add the string to `app/src/main/res/values/strings.xml` (English).
2. Add it to every `values-*/strings.xml`. Android lint fails on a missing one.
3. Plurals need every quantity the language uses.
4. To add a language, copy `values/strings.xml`, drop the `translatable="false"` lines and translate.
