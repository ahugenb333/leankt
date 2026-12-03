@file:OptIn(
    org.jetbrains.kotlin.fir.symbols.SymbolInternals::class,
    org.jetbrains.kotlin.fir.declarations.DirectDeclarationsAccess::class,
)

package io.github.ahugenb333.leankt.fir

import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.diagnostics.reportOn
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.DeclarationCheckers
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirFunctionChecker
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirRegularClassChecker
import org.jetbrains.kotlin.fir.analysis.extensions.FirAdditionalCheckersExtension
import org.jetbrains.kotlin.fir.containingClassLookupTag
import org.jetbrains.kotlin.fir.declarations.FirAnonymousInitializer
import org.jetbrains.kotlin.fir.declarations.FirConstructor
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.declarations.FirRegularClass
import org.jetbrains.kotlin.fir.declarations.FirVariable
import org.jetbrains.kotlin.fir.declarations.primaryConstructorIfAny
import org.jetbrains.kotlin.fir.declarations.utils.isData
import org.jetbrains.kotlin.fir.declarations.utils.isLocal
import org.jetbrains.kotlin.fir.declarations.utils.isSealed
import org.jetbrains.kotlin.fir.expressions.FirAnnotation
import org.jetbrains.kotlin.fir.expressions.FirBlock
import org.jetbrains.kotlin.fir.expressions.FirBooleanOperatorExpression
import org.jetbrains.kotlin.fir.expressions.FirComparisonExpression
import org.jetbrains.kotlin.fir.expressions.FirEqualityOperatorCall
import org.jetbrains.kotlin.fir.expressions.FirExpression
import org.jetbrains.kotlin.fir.expressions.FirFunctionCall
import org.jetbrains.kotlin.fir.expressions.FirLiteralExpression
import org.jetbrains.kotlin.fir.expressions.FirOperation
import org.jetbrains.kotlin.fir.expressions.FirQualifiedAccessExpression
import org.jetbrains.kotlin.fir.expressions.FirResolvedQualifier
import org.jetbrains.kotlin.fir.expressions.FirReturnExpression
import org.jetbrains.kotlin.fir.expressions.FirStatement
import org.jetbrains.kotlin.fir.expressions.FirTypeOperatorCall
import org.jetbrains.kotlin.fir.expressions.FirWhenExpression
import org.jetbrains.kotlin.fir.expressions.impl.FirElseIfTrueCondition
import org.jetbrains.kotlin.fir.expressions.unwrapArgument
import org.jetbrains.kotlin.fir.expressions.unwrapSmartcastExpression
import org.jetbrains.kotlin.fir.references.toResolvedCallableSymbol
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.resolve.providers.firProvider
import org.jetbrains.kotlin.fir.resolve.providers.symbolProvider
import org.jetbrains.kotlin.fir.symbols.FirBasedSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirConstructorSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirNamedFunctionSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirRegularClassSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirVariableSymbol
import org.jetbrains.kotlin.fir.types.ConeClassLikeType
import org.jetbrains.kotlin.fir.types.ConeFlexibleType
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.FirResolvedTypeRef
import org.jetbrains.kotlin.fir.types.classId
import org.jetbrains.kotlin.fir.types.coneType
import org.jetbrains.kotlin.fir.types.isMarkedNullable
import org.jetbrains.kotlin.fir.types.resolvedType
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.StandardClassIds
import org.jetbrains.kotlin.types.ConstantValueKind

internal class LeanKtCheckersExtension(session: FirSession) : FirAdditionalCheckersExtension(session) {
    override val declarationCheckers: DeclarationCheckers = object : DeclarationCheckers() {
        override val functionCheckers: Set<FirFunctionChecker> = setOf(LeanKtFunctionChecker)
        override val regularClassCheckers: Set<FirRegularClassChecker> = setOf(LeanKtClassChecker)
    }
}

private object LeanKtFunctionChecker : FirFunctionChecker(MppCheckerKind.Common) {
    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: org.jetbrains.kotlin.fir.declarations.FirFunction) {
        if (declaration !is FirNamedFunction) return
        if (!declaration.source.isUserCode()) return
        if (!declaration.annotations.hasVerified()) return

        if (declaration.containingClassLookupTag() != null || declaration.dispatchReceiverType != null || declaration.isLocal) {
            report(declaration.source, LeanKtMessages.TOP_LEVEL)
        }
        if (declaration.receiverParameter != null || declaration.contextParameters.isNotEmpty()) {
            report(declaration.source, LeanKtMessages.RECEIVER)
        }
        if (declaration.typeParameters.isNotEmpty()) {
            report(declaration.source, LeanKtMessages.GENERICS)
        }
        val returnSource = declaration.returnTypeRef.source
        if (returnSource == null || returnSource.kind is KtFakeSourceElementKind) {
            report(declaration.source, LeanKtMessages.EXPLICIT_RETURN)
        } else {
            checkSignatureType(declaration.returnTypeRef.coneType, declaration.returnTypeRef.source)
        }

        val locals = linkedSetOf<FirBasedSymbol<*>>()
        for (parameter in declaration.valueParameters) {
            if (parameter.defaultValue != null) report(parameter.source, LeanKtMessages.DEFAULT_ARGUMENT)
            if (parameter.isVararg) report(parameter.source, LeanKtMessages.VARARG)
            checkSignatureType(parameter.returnTypeRef.coneType, parameter.source)
            locals += parameter.symbol
        }

        val body = declaration.body
        if (body == null) {
            report(declaration.source, LeanKtMessages.NO_BODY)
            return
        }
        checkBlock(body, Scope(context.session, locals), allowReturn = true)
    }
}

private object LeanKtClassChecker : FirRegularClassChecker(MppCheckerKind.Common) {
    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: FirRegularClass) {
        if (!declaration.source.isUserCode()) return
        if (declaration.annotations.hasVerified()) {
            checkVerifiedInterface(declaration)
            return
        }
        val sealedSupers = declaration.superTypeRefs.mapNotNull { ref ->
            val classId = (ref as? FirResolvedTypeRef)?.coneType?.classId ?: return@mapNotNull null
            val symbol = context.session.symbolProvider.getClassLikeSymbolByClassId(classId) as? FirRegularClassSymbol
                ?: return@mapNotNull null
            symbol.takeIf { it.fir.isVerifiedSealed() }
        }
        if (sealedSupers.isEmpty()) return
        for (superSymbol in sealedSupers) {
            val superFile = context.session.firProvider.getFirClassifierContainerFileIfAny(superSymbol)
            if (superFile?.symbol != context.containingFileSymbol) {
                report(declaration.source, LeanKtMessages.SAME_FILE)
            }
        }
        if (!declaration.isVerifiedDataValue(context.session)) {
            report(declaration.source, LeanKtMessages.DATA_SUBTYPE)
            return
        }
        checkDataShape(declaration)
    }

    context(context: CheckerContext, reporter: DiagnosticReporter)
    private fun checkVerifiedInterface(declaration: FirRegularClass) {
        if (!declaration.isVerifiedSealed()) {
            report(declaration.source, LeanKtMessages.SEALED)
            return
        }
        rejectExtraMembers(declaration, allowConstructorParameters = false)
        val file = context.containingFileSymbol?.fir ?: return
        val subtypes = file.regularClasses().filter { it.directlyExtends(declaration.symbol.classId) }
        if (subtypes.isEmpty()) report(declaration.source, LeanKtMessages.NO_SUBTYPES)
        for (subtype in subtypes) {
            if (!subtype.isVerifiedDataValue(context.session)) report(subtype.source, LeanKtMessages.DATA_SUBTYPE)
        }
    }
}

private class Scope(
    val session: FirSession,
    val locals: Set<FirBasedSymbol<*>>,
    val subjectSymbols: Set<FirBasedSymbol<*>> = emptySet(),
    val branchClassId: ClassId? = null,
) {
    fun withLocal(symbol: FirBasedSymbol<*>): Scope = Scope(session, locals + symbol, subjectSymbols, branchClassId)

    fun withSubjects(symbols: Set<FirBasedSymbol<*>>): Scope =
        Scope(session, locals, subjectSymbols + symbols, branchClassId)

    fun inBranch(classId: ClassId): Scope = Scope(session, locals, subjectSymbols, classId)
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun checkBlock(block: FirBlock, scope: Scope, allowReturn: Boolean) {
    var current = scope
    val statements = block.statements
    if (statements.isEmpty()) {
        report(block.source, LeanKtMessages.EXPRESSION)
        return
    }
    for ((index, statement) in statements.withIndex()) {
        val last = index == statements.lastIndex
        when (statement) {
            is FirReturnExpression -> {
                if (!allowReturn || !last) report(statement.source, LeanKtMessages.EARLY_RETURN)
                checkExpression(statement.result, current)
            }
            is FirVariable -> {
                if (!statement.source.isUserCode()) {
                    current = current.withSubjects(setOf(statement.symbol))
                    continue
                }
                if (statement.isVar) report(statement.source, LeanKtMessages.VAR)
                if (statement.delegate != null || statement.getter?.body != null || statement.setter?.body != null) {
                    report(statement.source, LeanKtMessages.MEMBER)
                }
                val initializer = statement.initializer
                if (initializer == null) report(statement.source, LeanKtMessages.EXPRESSION)
                else checkExpression(initializer, current)
                val type = statement.returnTypeRef.coneType
                if (type.kind(current.session) == TypeKind.OTHER) {
                    reportType(type, statement.source)
                }
                current = current.withLocal(statement.symbol)
                if (last) report(statement.source, LeanKtMessages.EXPRESSION)
            }
            is FirExpression if last -> checkExpression(statement, current)
            else -> report(statement.source, LeanKtMessages.EXPRESSION)
        }
    }
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun checkExpression(expression: FirExpression, scope: Scope) {
    val unwrapped = expression.unwrapSmartcastExpression().unwrapArgument()
    if (unwrapped !== expression) {
        checkExpression(unwrapped, scope)
        return
    }
    when (expression) {
        is FirLiteralExpression -> checkLiteral(expression)
        is FirElseIfTrueCondition -> report(expression.source, LeanKtMessages.EXPRESSION)
        is FirTypeOperatorCall -> report(expression.source, LeanKtMessages.EXPRESSION)
        is FirWhenExpression -> checkWhen(expression, scope)
        is FirEqualityOperatorCall -> checkEquality(expression, scope)
        is FirComparisonExpression -> {
            if (expression.operation !in COMPARISON_OPERATIONS) {
                report(expression.source, LeanKtMessages.EXPRESSION)
            } else {
                checkCall(expression.compareToCall, scope)
            }
        }
        is FirBooleanOperatorExpression -> {
            checkExpression(expression.leftOperand, scope)
            checkExpression(expression.rightOperand, scope)
        }
        is FirFunctionCall -> checkCall(expression, scope)
        is FirResolvedQualifier -> {
            val classId = (expression.qualifierSymbol as? FirRegularClassSymbol)?.classId
            if (classId == null || !isVerifiedDataValue(classId, scope.session)) {
                report(expression.source, LeanKtMessages.EXPRESSION)
            }
        }
        is FirQualifiedAccessExpression -> checkQualifiedAccess(expression, scope)
        is org.jetbrains.kotlin.fir.expressions.FirErrorExpression -> Unit
        else -> report(expression.source, "${LeanKtMessages.EXPRESSION} (${expression::class.simpleName})")
    }
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun checkLiteral(expression: FirLiteralExpression) {
    when (expression.kind) {
        ConstantValueKind.Int, ConstantValueKind.Boolean -> Unit
        else -> report(expression.source, LeanKtMessages.TYPE)
    }
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun checkWhen(expression: FirWhenExpression, scope: Scope) {
    if (expression.branches.any { it.hasGuard }) {
        report(expression.source, LeanKtMessages.WHEN_GUARD)
        return
    }
    val subject = expression.subjectVariable
    if (subject == null) {
        checkIf(expression, scope)
        return
    }
    val initializer = subject.initializer?.unwrapSmartcastExpression()?.unwrapArgument()
    if (initializer == null || !initializer.isSimpleName(scope)) {
        report(subject.source ?: expression.source, LeanKtMessages.WHEN_SUBJECT)
        return
    }
    val subjectType = initializer.resolvedType
    if (subjectType.kind(scope.session) != TypeKind.SEALED) {
        report(expression.source, LeanKtMessages.WHEN_SUBJECT)
        return
    }
    val subjects = buildSet {
        add(subject.symbol)
        initializer.referencedSymbol()?.let { add(it) }
    }
    val branchScope = scope.withSubjects(subjects)
    for (branch in expression.branches) {
        val condition = branch.condition
        if (condition is FirElseIfTrueCondition) {
            report(expression.source, LeanKtMessages.ELSE_BRANCH)
            continue
        }
        if (condition !is FirTypeOperatorCall || condition.operation != FirOperation.IS) {
            report(condition.source, LeanKtMessages.WHEN_CONDITION)
            continue
        }
        val typeId = condition.conversionTypeRef.coneType.classId
        if (typeId == null || !isDirectDataSubtype(typeId, subjectType.classId, scope.session)) {
            report(condition.source, LeanKtMessages.WHEN_CONDITION)
            continue
        }
        checkBlock(branch.result, branchScope.inBranch(typeId), allowReturn = false)
    }
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun checkIf(expression: FirWhenExpression, scope: Scope) {
    val conditions = expression.branches.filter { it.condition !is FirElseIfTrueCondition }
    val elses = expression.branches.filter { it.condition is FirElseIfTrueCondition }
    if (conditions.size != 1 || elses.size != 1) {
        report(expression.source, LeanKtMessages.WHEN_CONDITION)
        return
    }
    checkExpression(conditions.single().condition, scope)
    checkBlock(conditions.single().result, scope, allowReturn = false)
    checkBlock(elses.single().result, scope, allowReturn = false)
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun checkEquality(expression: FirEqualityOperatorCall, scope: Scope) {
    if (expression.operation != FirOperation.EQ && expression.operation != FirOperation.NOT_EQ) {
        report(expression.source, LeanKtMessages.EXPRESSION)
        return
    }
    val arguments = expression.argumentList.arguments
    if (arguments.size != 2) {
        report(expression.source, LeanKtMessages.EXPRESSION)
        return
    }
    arguments.forEach { checkExpression(it, scope) }
    val kinds = arguments.map { it.unwrapSmartcastExpression().resolvedType.kind(scope.session) }
    if (kinds.any { it != TypeKind.INT && it != TypeKind.BOOLEAN } || kinds[0] != kinds[1]) {
        report(expression.source, LeanKtMessages.TYPE)
    }
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun checkCall(call: FirFunctionCall, scope: Scope) {
    if (call.typeArguments.isNotEmpty() || call.contextArguments.isNotEmpty()) {
        report(call.source, LeanKtMessages.GENERICS)
        return
    }
    when (val symbol = call.calleeReference.toResolvedCallableSymbol()) {
        is FirConstructorSymbol -> {
            val classId = symbol.resolvedReturnType.classId
            if (classId == null || !isVerifiedDataValue(classId, scope.session)) {
                report(call.source, LeanKtMessages.EXPRESSION)
            }
            checkCallArguments(call, scope)
        }
        is FirNamedFunctionSymbol -> {
            val name = symbol.name.asString()
            val owner = symbol.callableId.classId?.asSingleFqName()?.asString()
            when {
                owner == "kotlin.Int" && name in INT_OPERATORS -> checkCallArguments(call, scope)
                owner == "kotlin.Int" && name == "compareTo" -> checkCallArguments(call, scope)
                owner == "kotlin.Boolean" && name == "not" -> checkCallArguments(call, scope)
                name in COMPARISONS -> checkCallArguments(call, scope)
                owner == "kotlin.Int" && name in INT_DIVISION -> report(call.source, LeanKtMessages.DIVISION)
                symbol.fir.annotations.hasVerified() -> checkCallArguments(call, scope)
                else -> report(call.source, "${LeanKtMessages.EXPRESSION} ($owner.$name)")
            }
        }
        else -> report(call.source, "${LeanKtMessages.EXPRESSION} (${call.calleeReference.toResolvedCallableSymbol()?.name})")
    }
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun checkCallArguments(call: FirFunctionCall, scope: Scope) {
    call.dispatchReceiver?.let { checkExpression(it, scope) }
    call.extensionReceiver?.let { checkExpression(it, scope) }
    call.argumentList.arguments.forEach { checkExpression(it.unwrapArgument(), scope) }
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun checkQualifiedAccess(expression: FirQualifiedAccessExpression, scope: Scope) {
    val receiver = expression.explicitReceiver?.unwrapSmartcastExpression()?.unwrapArgument()
    if (receiver != null) {
        val receiverSymbol = receiver.referencedSymbol()
        val property = expression.calleeReference.toResolvedCallableSymbol()
        val branch = scope.branchClassId
        if (receiverSymbol != null &&
            receiverSymbol in scope.subjectSymbols &&
            property != null &&
            branch != null &&
            isConstructorProperty(branch, property.name, scope.session)
        ) {
            return
        }
        report(expression.source, LeanKtMessages.EXPRESSION)
        return
    }
    if (expression.isSimpleName(scope)) {
        val kind = expression.resolvedType.kind(scope.session)
        if (kind == TypeKind.OTHER) reportType(expression.resolvedType, expression.source)
        return
    }
    val classId = expression.resolvedType.classId
    if (classId != null && isVerifiedDataValue(classId, scope.session)) return
    report(expression.source, LeanKtMessages.EXPRESSION)
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun checkSignatureType(type: ConeKotlinType, source: KtSourceElement?) {
    when (type.kind(context.session)) {
        TypeKind.INT, TypeKind.BOOLEAN, TypeKind.SEALED -> Unit
        else -> reportType(type, source)
    }
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun reportType(type: ConeKotlinType, source: KtSourceElement?) {
    val message = when {
        type.isMarkedNullable -> LeanKtMessages.NULLABLE
        (type as? ConeClassLikeType)?.typeArguments?.isNotEmpty() == true -> LeanKtMessages.GENERICS
        else -> LeanKtMessages.TYPE
    }
    report(source, message)
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun checkDataShape(declaration: FirRegularClass) {
    rejectExtraMembers(declaration, allowConstructorParameters = true)
    if (declaration.classKind != ClassKind.CLASS) return
    val constructor = declaration.primaryConstructorIfAny(context.session) ?: run {
        report(declaration.source, LeanKtMessages.MEMBER)
        return
    }
    val parameters = constructor.valueParameterSymbols
    if (parameters.isEmpty()) return
    val properties = declaration.declarations.filterIsInstance<FirVariable>().filter {
        it.source?.kind == KtFakeSourceElementKind.PropertyFromParameter
    }
    if (properties.size != parameters.size || properties.any { it.isVar }) {
        report(declaration.source, LeanKtMessages.MEMBER)
        return
    }
    for (property in properties) {
        checkSignatureType(property.returnTypeRef.coneType, property.source)
    }
}

context(context: CheckerContext, reporter: DiagnosticReporter)
private fun rejectExtraMembers(declaration: FirRegularClass, allowConstructorParameters: Boolean) {
    for (member in declaration.declarations) {
        if (!member.source.isUserCode()) continue
        when (member) {
            is FirConstructor -> if (member.body != null) report(member.source, LeanKtMessages.MEMBER)
            is FirNamedFunction -> report(member.source, LeanKtMessages.MEMBER)
            is FirVariable -> {
                val fromParameter = member.source?.kind == KtFakeSourceElementKind.PropertyFromParameter
                if (fromParameter && allowConstructorParameters && !member.isVar) continue
                report(member.source, LeanKtMessages.MEMBER)
            }
            is FirAnonymousInitializer -> report(member.source, LeanKtMessages.MEMBER)
            else -> report(member.source, LeanKtMessages.MEMBER)
        }
    }
}

context(_: CheckerContext, reporter: DiagnosticReporter)
private fun report(source: KtSourceElement?, message: String) {
    if (source == null) return
    reporter.reportOn(source, LeanKtDiagnostics.LEANKT_ERROR, message)
}

private fun FirExpression.isSimpleName(scope: Scope): Boolean {
    val expression = unwrapSmartcastExpression().unwrapArgument()
    if (expression !is FirQualifiedAccessExpression || expression.explicitReceiver != null) return false
    val symbol = expression.referencedSymbol() ?: return false
    return symbol in scope.locals || (symbol is FirVariableSymbol<*> && symbol.fir.isLocal)
}

private fun FirExpression.referencedSymbol(): FirBasedSymbol<*>? {
    val expression = unwrapSmartcastExpression().unwrapArgument()
    return (expression as? FirQualifiedAccessExpression)?.calleeReference?.toResolvedCallableSymbol()
}

private fun List<FirAnnotation>.hasVerified(): Boolean = any { annotation ->
    annotation.annotationTypeRef.coneType.classId?.asSingleFqName()?.asString() == VERIFIED_FQ_NAME
}

private fun KtSourceElement?.isUserCode(): Boolean = this != null && kind !is KtFakeSourceElementKind

private fun FirRegularClass.isVerifiedSealed(): Boolean =
    annotations.hasVerified() && classKind == ClassKind.INTERFACE && isSealed && typeParameters.isEmpty()

private fun FirRegularClass.isVerifiedDataValue(session: FirSession): Boolean {
    if (!isData) return false
    if (classKind != ClassKind.CLASS && classKind != ClassKind.OBJECT) return false
    return superTypeRefs.any { ref ->
        val classId = (ref as? FirResolvedTypeRef)?.coneType?.classId ?: return@any false
        regularClass(classId, session)?.isVerifiedSealed() == true
    }
}

private fun FirRegularClass.directlyExtends(classId: ClassId): Boolean =
    superTypeRefs.any { (it as? FirResolvedTypeRef)?.coneType?.classId == classId }

private fun FirFile.regularClasses(): List<FirRegularClass> = declarations.filterIsInstance<FirRegularClass>()

private fun regularClass(classId: ClassId, session: FirSession): FirRegularClass? =
    (session.symbolProvider.getClassLikeSymbolByClassId(classId) as? FirRegularClassSymbol)?.fir

private fun isVerifiedDataValue(classId: ClassId, session: FirSession): Boolean =
    regularClass(classId, session)?.isVerifiedDataValue(session) == true

private fun isDirectDataSubtype(subtype: ClassId, sealedType: ClassId?, session: FirSession): Boolean {
    if (sealedType == null || !isVerifiedDataValue(subtype, session)) return false
    val klass = regularClass(subtype, session) ?: return false
    return klass.directlyExtends(sealedType)
}

private fun isConstructorProperty(classId: ClassId, name: Name, session: FirSession): Boolean {
    val klass = regularClass(classId, session) ?: return false
    val fromProperty = klass.declarations.filterIsInstance<FirVariable>().any { property ->
        property.name == name && !property.isVar && property.source?.kind == KtFakeSourceElementKind.PropertyFromParameter
    }
    if (fromProperty) return true
    val constructor = klass.primaryConstructorIfAny(session) ?: return false
    return constructor.valueParameterSymbols.any { it.name == name }
}

private enum class TypeKind { INT, BOOLEAN, SEALED, DATA_SUBTYPE, OTHER }

private fun ConeKotlinType.kind(session: FirSession): TypeKind {
    val expanded = fullyExpandedType(session)
    if (expanded.isMarkedNullable || expanded is ConeFlexibleType) return TypeKind.OTHER
    val classLike = expanded as? ConeClassLikeType ?: return TypeKind.OTHER
    if (classLike.typeArguments.isNotEmpty()) return TypeKind.OTHER
    val classId = classLike.classId
    if (classId == StandardClassIds.Int) return TypeKind.INT
    if (classId == StandardClassIds.Boolean) return TypeKind.BOOLEAN
    val klass = regularClass(classId, session) ?: return TypeKind.OTHER
    return when {
        klass.isVerifiedSealed() -> TypeKind.SEALED
        klass.isVerifiedDataValue(session) -> TypeKind.DATA_SUBTYPE
        else -> TypeKind.OTHER
    }
}

private val INT_OPERATORS = setOf("plus", "minus", "times", "unaryMinus")
private val INT_DIVISION = setOf("div", "rem", "mod")
private val COMPARISONS = setOf("less", "lessOrEqual", "greater", "greaterOrEqual")

private val COMPARISON_OPERATIONS = setOf(
    FirOperation.LT,
    FirOperation.GT,
    FirOperation.LT_EQ,
    FirOperation.GT_EQ,
)
